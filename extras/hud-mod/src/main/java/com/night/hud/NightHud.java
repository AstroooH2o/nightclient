package com.night.hud;

import com.google.gson.Gson;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class NightHud implements ClientModInitializer {
    public static class Config {
        public boolean enabled = true;
        public boolean showFps = true;
        public boolean showCoords = true;
        public boolean showDirection = true;
        public boolean showBiome = true;
        public boolean showRam = true;
        public boolean showPing = true;
        public int x = 6;
        public int y = 6;
        public int color = 0xFFFFFF;
        public int accentColor = 0xB388FF;
        public float scale = 1.0f;
    }

    private static final Gson GSON = new Gson();
    private final Config config = new Config();

    @Override
    public void onInitializeClient() {
        loadConfig();
        HudRenderCallback.EVENT.register((context, tickDelta) -> render(context));
    }

    private void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!config.enabled || mc.player == null || mc.options.hudHidden || mc.debugHud.shouldShowDebugHud()) {
            return;
        }

        List<String> lines = new ArrayList<>();
        if (config.showFps) lines.add("\u25C6 FPS \u00BB " + mc.getCurrentFps());
        BlockPos pos = mc.player.getBlockPos();
        if (config.showCoords) lines.add("\u25C6 XYZ \u00BB " + pos.getX() + " " + pos.getY() + " " + pos.getZ());
        if (config.showDirection) {
            var facing = mc.player.getHorizontalFacing();
            lines.add("\u25C6 Direzione \u00BB " + facing.asString().toUpperCase());
        }
        if (config.showBiome && mc.world != null) {
            var biome = mc.world.getBiome(mc.player.getBlockPos()).getKey().orElse(null);
            if (biome != null) lines.add("\u25C6 Bioma \u00BB " + biome.getValue().getPath());
        }
        if (config.showRam) {
            long used = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024 / 1024;
            long max = Runtime.getRuntime().maxMemory() / 1024 / 1024;
            lines.add("\u25C6 RAM \u00BB " + used + " / " + max + " MB");
        }
        if (config.showPing) {
            ClientPlayNetworkHandler net = mc.getNetworkHandler();
            if (net != null) {
                var info = net.getPlayerListEntry(mc.player.getUuid());
                if (info != null) lines.add("\u25C6 Ping \u00BB " + info.getLatency() + " ms");
            }
        }

        int y = config.y;
        for (String line : lines) {
            ctx.drawTextWithShadow(mc.textRenderer, Text.literal(line), config.x, y,
                    lines.indexOf(line) == 0 ? config.accentColor : config.color);
            y += 11;
        }
    }

    private void loadConfig() {
        Path file = Path.of("config", "nighthud.json");
        try {
            if (Files.exists(file)) {
                Config loaded = GSON.fromJson(Files.readString(file), Config.class);
                if (loaded != null) copy(loaded, config);
            } else {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(config));
            }
        } catch (IOException ignored) {
        }
    }

    private void copy(Config from, Config to) {
        to.enabled = from.enabled;
        to.showFps = from.showFps;
        to.showCoords = from.showCoords;
        to.showDirection = from.showDirection;
        to.showBiome = from.showBiome;
        to.showRam = from.showRam;
        to.showPing = from.showPing;
        to.x = from.x;
        to.y = from.y;
        to.color = from.color;
        to.accentColor = from.accentColor;
        to.scale = from.scale;
    }
}
