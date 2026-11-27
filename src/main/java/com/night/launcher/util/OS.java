package com.night.launcher.util;
import java.nio.file.Path;

public final class OS {
    public enum Type {WINDOWS, LINUX, MACOS}

    private static final Type CURRENT = detect();

    private OS() {
    }

    private static Type detect() {
        String s = System.getProperty("os.name").toLowerCase();
        if (s.contains("win")) return Type.WINDOWS;
        if (s.contains("mac") || s.contains("darwin")) return Type.MACOS;
        return Type.LINUX;
    }

    public static Type type() {
        return CURRENT;
    }

    public static String mcName() {
        return switch (CURRENT) {
            case WINDOWS -> "windows";
            case MACOS -> "osx";
            case LINUX -> "linux";
        };
    }

    public static String classifier() {
        String arch = System.getProperty("os.arch").contains("64") ? "64" : "32";
        return switch (CURRENT) {
            case WINDOWS -> "windows-" + arch;
            case MACOS -> arch.equals("64") ? "macos" : "macos-" + arch;
            case LINUX -> "linux-" + arch;
        };
    }

    public static String nativeSuffix() {
        return switch (CURRENT) {
            case WINDOWS -> ".dll";
            case MACOS -> ".jnilib";
            case LINUX -> ".so";
        };
    }

    public static String exeSuffix() {
        return CURRENT == Type.WINDOWS ? ".exe" : "";
    }

    public static String pathSeparator() {
        return CURRENT == Type.WINDOWS ? ";" : ":";
    }

    public static void openFolder(Path p) {
        try {
            switch (CURRENT) {
                case WINDOWS -> new ProcessBuilder("explorer", p.toAbsolutePath().toString()).start();
                case MACOS -> new ProcessBuilder("open", p.toAbsolutePath().toString()).start();
                case LINUX -> new ProcessBuilder("xdg-open", p.toAbsolutePath().toString()).start();
            }
        } catch (Exception ignored) {
        }
    }

    public static void openBrowser(String url) {
        try {
            switch (CURRENT) {
                case WINDOWS -> new ProcessBuilder("cmd", "/c", "start", url).start();
                case MACOS -> new ProcessBuilder("open", url).start();
                case LINUX -> new ProcessBuilder("xdg-open", url).start();
            }
        } catch (Exception ignored) {
        }
    }
}
