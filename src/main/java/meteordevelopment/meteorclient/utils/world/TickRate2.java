/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.utils.world;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.utils.PostInit;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.function.BooleanSupplier;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class TickRate2 {
    private TickRate2() {}

    /**
     * @see MinecraftServer#tickChildren(BooleanSupplier)
     */
    private final static long TICKS_PER_SYNC = 20;
    private final static long WINDOW_TIME = 30_000_000_000L;

    private static final Object lock = new Object();
    private static final ArrayDeque<Long> samples = new ArrayDeque<>();
    private static long lastUpdateTime;

    @PostInit
    public static void init() {
        MeteorClient.EVENT_BUS.subscribe(TickRate2.class);
    }

    @EventHandler(priority = 500)
    private static void onPacketReceive(PacketEvent.Receive event) {
        long now = System.nanoTime();

        synchronized (lock) {
            if (isValidUpdatePacket(event.packet)) {
                lastUpdateTime = now;
            }

            switch (event.packet) {
                // Only the join and clock change packets carry clock updates, not the timed sync
                case ClientboundSetTimePacket packet when packet.clockUpdates().isEmpty() -> {
                    samples.addLast(now);

                    while (samples.size() > 2) {
                        Iterator<Long> iterator = samples.iterator();
                        iterator.next();
                        if (now - iterator.next() < WINDOW_TIME) break;
                        samples.removeFirst();
                    }
                }
                // Sent on target tickrate changes so samples are no longer valid
                case ClientboundTickingStatePacket _ -> samples.clear();
                case ClientboundLoginPacket _ -> {
                    samples.clear();
                    lastUpdateTime = -1;
                }
                default -> {}
            }
        }
    }

    public static float getTickRate() {
        // The server keeps sending syncs while frozen so counting them can't detect it
        if (!Utils.canUpdate() || mc.level.tickRateManager().isFrozen()) return 0;

        float target = mc.level.tickRateManager().tickrate();
        long now = System.nanoTime();

        synchronized (lock) {
            if (samples.size() < 2) return target;

            long first = samples.getFirst();
            long last = samples.getLast();

            long ticks = TICKS_PER_SYNC * (samples.size() - 1);
            float tps = ticks / seconds(last - first);

            // If the next sync is overdue the server can't have done more than one sync's worth of
            // ticks, otherwise it would have been sent, this makes the estimate drop while the server
            // is stalled rather than once it recovers
            float bound = (ticks + TICKS_PER_SYNC) / seconds(now - first);

            return Math.clamp(Math.min(tps, bound), 0.0f, target);
        }
    }

    /**
     * @see TickRate2#isValidUpdatePacket(Packet)
     *
     * @return Seconds since receiving a packet the server only sends while ticking, 0 if none
     * have been received.
     */
    public static float getTimeSinceLastTick() {
        if (!Utils.canUpdate()) return 0f;

        synchronized (lock) {
            if (lastUpdateTime == -1) return 0f;
            return seconds(System.nanoTime() - lastUpdateTime);
        }
    }

    /**
     * Checks if a packet is sent by the server during a tick. SetTime is always sent every 20 ticks,
     * others are sent per-tick under certain conditions (block updates, entity updates, etc.)
     *
     * <ul>
     *     <li>{@link MinecraftServer#tickChildren(BooleanSupplier)} (SetTime) </li>
     *     <li>
     *         {@link ServerLevel#tick(BooleanSupplier)} (MoveEntity, EntityPositionSync, SetEntityMotion,
     *         RotateHead, BlockUpdate, SectionBlocksUpdate)
     *     </li>
     * </ul>
     */
    private static boolean isValidUpdatePacket(Packet<?> packet) {
        return packet instanceof ClientboundSetTimePacket
            || packet instanceof ClientboundMoveEntityPacket
            || packet instanceof ClientboundEntityPositionSyncPacket
            || packet instanceof ClientboundSetEntityMotionPacket
            || packet instanceof ClientboundRotateHeadPacket
            || packet instanceof ClientboundBlockUpdatePacket
            || packet instanceof ClientboundSectionBlocksUpdatePacket;
    }

    private static float seconds(long nanos) {
        return nanos / 1_000_000_000F;
    }
}
