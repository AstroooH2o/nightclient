package com.night.launcher.core;

import com.night.launcher.util.OS;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public class JavaLocator {
    /** Cerca installazioni Java adatte (>= major) nel sistema. */
    public static List<Path> findJavaHomes() {
        List<Path> homes = new ArrayList<>();
        switch (OS.type()) {
            case WINDOWS -> {
                for (String base : List.of("C:/Program Files/Java", "C:/Program Files/Eclipse Adoptium",
                        "C:/Program Files/Microsoft", "C:/Program Files/Zulu", "C:/Program Files/BellSoft",
                        System.getenv("LOCALAPPDATA") + "/Programs/Java", System.getenv("ProgramFiles") + "/Java")) {
                    if (base == null) continue;
                    scanDir(Path.of(base), homes);
                }
            }
            case MACOS -> {
                scanDir(Path.of("/Library/Java/JavaVirtualMachines"), homes);
            }
            case LINUX -> {
                scanDir(Path.of("/usr/lib/jvm"), homes);
                scanDir(Path.of(System.getProperty("user.home"), ".jdks"), homes);
            }
        }
        return homes;
    }

    private static void scanDir(Path base, List<Path> homes) {
        if (base == null || Files.notExists(base)) return;
        try (Stream<Path> s = Files.list(base)) {
            s.filter(Files::isDirectory).forEach(dir -> {
                Optional<Path> exe = javaIn(dir);
                if (exe.isPresent()) homes.add(dir);
            });
        } catch (IOException ignored) {
        }
    }

    private static Optional<Path> javaIn(Path home) {
        for (String candidate : List.of("bin/java" + OS.exeSuffix(),
                "Contents/Home/bin/java" + OS.exeSuffix(),
                "zulu-" + home.getFileName() + "/bin/java" + OS.exeSuffix())) {
            Path p = home.resolve(candidate);
            if (Files.exists(p)) return Optional.of(p);
        }
        return Optional.empty();
    }

    /** Versione major di un eseguibile java (0 se sconosciuta). */
    public static int majorVersion(Path javaExe) {
        try {
            Process p = new ProcessBuilder(javaExe.toAbsolutePath().toString(), "-version")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes());
            p.waitFor();
            var m = java.util.regex.Pattern.compile("version \"(\\d+)(?:\\.(\\d+))?").matcher(out);
            if (m.find()) {
                int first = Integer.parseInt(m.group(1));
                if (first == 1 && m.group(2) != null) return Integer.parseInt(m.group(2));
                return first;
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    /** Trova un java >= required: prima quello scelto dall'utente, poi il PATH, poi installazioni trovate. */
    public static Optional<Path> select(String userSetting, int required) {
        if (userSetting != null && !userSetting.isBlank()) {
            Path p = Path.of(userSetting, "bin/java" + OS.exeSuffix());
            if (Files.notExists(p)) p = Path.of(userSetting);
            if (Files.exists(p) && majorVersion(p) >= required) return Optional.of(p.toAbsolutePath());
        }
        try {
            Path p = Path.of("java" + OS.exeSuffix()).toAbsolutePath();
            if (Files.exists(p) && majorVersion(p) >= required) return Optional.of(p);
        } catch (Exception ignored) {
        }
        for (Path home : findJavaHomes()) {
            Optional<Path> exe = javaIn(home);
            if (exe.isPresent() && majorVersion(exe.get()) >= required) return exe;
        }
        return Optional.empty();
    }
}
