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
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

import java.util.ArrayDeque;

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

            Sample sample = new Sample(realTime, gameTime);

            ChatUtils.infoPrefix("Tickrate", "%d", packet.gameTime());
        }
    }

    public static float getTickRate() {
        if (!Utils.canUpdate()) return 0;

        return 0;
    }

    public static float getTimeSinceLastTick() {
        if (!Utils.canUpdate()) return 0;

        return 0;
    }

    private static void reset() {
        lastUpdateTime = -1L;
        samples.clear();
    }

    private record Sample(long realTime, long gameTime) {}
}
