package com.night.launcher.perf;

import java.util.List;

public final class JvmPresets {
    private JvmPresets() {
    }

    /** Flag G1GC orientati a FPS e latenza stabile (stile Lunar/Badlion). */
    public static List<String> flags() {
        return List.of(
                "-XX:+UseG1GC",
                "-XX:+ParallelRefProcEnabled",
                "-XX:MaxGCPauseMillis=200",
                "-XX:+UnlockExperimentalVMOptions",
                "-XX:G1NewSizePercent=20",
                "-XX:G1ReservePercent=20",
                "-XX:G1HeapRegionSize=32M",
                "-XX:G1HeapWastePercent=5",
                "-XX:G1MixedGCCountTarget=4",
                "-XX:InitiatingHeapOccupancyPercent=15",
                "-XX:G1MixedGCLiveThresholdPercent=90",
                "-XX:G1RSetUpdatingPauseTimePercent=5",
                "-XX:SurvivorRatio=32",
                "-XX:+PerfDisableSharedMem",
                "-XX:MaxTenuringThreshold=1",
                "-XX:+DisableExplicitGC",
                "-Dusing.aikars.flags=https://mcflags.emc.gs",
                "-Daikars.new.flags=true"
        );
    }

    /** Suggerimenti extra per il massimo FPS (mod installabili con un click dalla UI). */
    public static List<String> recommendedMods() {
        return List.of("sodium", "lithium", "sodium-extra", "reese-sodium-options", "ferrite-core", "c2me-fabric");
    }
}
