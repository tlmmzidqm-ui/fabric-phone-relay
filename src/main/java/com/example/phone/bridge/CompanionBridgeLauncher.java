package com.example.phone.bridge;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class CompanionBridgeLauncher {
    private CompanionBridgeLauncher() {}

    public static boolean launch(Path bridgeScriptPath, String mode, String urlOrQuery) {
        if (bridgeScriptPath == null || !Files.isRegularFile(bridgeScriptPath)) {
            return false;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(detectPythonExecutable());
        cmd.add(bridgeScriptPath.toAbsolutePath().toString());
        if (mode != null && !mode.isBlank()) {
            cmd.add("--mode");
            cmd.add(mode);
        }
        if (urlOrQuery != null && !urlOrQuery.isBlank()) {
            cmd.add("--target");
            cmd.add(urlOrQuery);
        }
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(bridgeScriptPath.getParent().toFile());
        pb.inheritIO();
        try {
            pb.start();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static String detectPythonExecutable() {
        String os = System.getProperty("os.name", "").toLowerCase();
        return os.contains("win") ? "python" : "python3";
    }
}
