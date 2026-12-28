/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.utils.world;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.utils.PostInit;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.function.BooleanSupplier;

import static meteordevelopment.meteorclient.MeteorClient.mc;

public class TickRate2 {
    private TickRate2() {}

    private static final ArrayDeque<Sample> samples = new ArrayDeque<>();
    private static long lastUpdateTime;
    private static long timeGameJoined;

    @PostInit
    public static void init() {
        MeteorClient.EVENT_BUS.subscribe(TickRate2.class);
    }

    @EventHandler
    private static void onGameJoined(GameJoinedEvent event) {
        reset();
    }

    @EventHandler(priority = 500)
    private static void onPacketReceive(PacketEvent.Receive event) {
        if (event.packet instanceof ClientboundSetTimePacket packet) {
            long realTime = System.currentTimeMillis();
            long gameTime = packet.gameTime();

            samples.add(new Sample(realTime, gameTime));
        }

        if (isValidUpdatePacket(event.packet)) lastUpdateTime = System.currentTimeMillis();
    }

    public static float getTickRate() {
        if (!Utils.canUpdate()) return 0;

        float targetRate = mc.level.tickRateManager().tickrate();
        if (samples.size() < 20) return targetRate;

        for (Sample sample: samples) {

        }

        return 0;
    }

    /**
     * With entities or block changes nearby this is accurate to ~1 tick, in an empty area it can only be
     * accurate to ~1 since packets beside SetTime are not always sent
     *
     * @see TickRate2#isValidUpdatePacket(Packet)
     *
     * @return Seconds since receiving a packet the server only sends while ticking, 0 if none
     * have been received.
     */
    public static float getTimeSinceLastTick() {
        if (!Utils.canUpdate() || lastUpdateTime == -1) return 0f;

        float now = System.currentTimeMillis();
        float elapsed = (now - lastUpdateTime) / 1000f;

        return elapsed < 1.5f ? 0f : elapsed;
    }

    private static void addSample(long gameTime) {
        long realTime = System.currentTimeMillis();
        Sample last = samples.peekLast();

        if (last != null) {
            long ticks = gameTime - last.gameTime;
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
     * @return Whether the packet is valid evidence of a server tick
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

    private static void reset() {
        lastUpdateTime = -1L;
        samples.clear();
    }

    private record Sample(long realTime, long gameTime) {}
}
