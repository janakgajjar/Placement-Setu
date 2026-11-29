package com.placementsetu.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lightweight, zero-dependency .env loader for Spring Boot.
 * Reads environment variables from the root .env file and sets them
 * as Java System Properties and Spring Environment properties.
 */
public final class DotenvLoader {

    private DotenvLoader() {}

    public static Map<String, Object> load() {
        Map<String, Object> envMap = new HashMap<>();
        Path envPath = findDotenvPath();

        if (envPath == null) {
            System.out.println("[DotenvLoader] No .env file found in candidate locations.");
            return envMap;
        }

        try {
            List<String> lines = Files.readAllLines(envPath, StandardCharsets.UTF_8);
            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int eqIdx = line.indexOf('=');
                if (eqIdx > 0) {
                    String key = line.substring(0, eqIdx).trim();
                    String val = line.substring(eqIdx + 1).trim();

                    // Strip matching quotes if wrapped
                    if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
                        if (val.length() >= 2) {
                            val = val.substring(1, val.length() - 1);
                        }
                    }

                    envMap.put(key, val);

                    // Always set as System Property so that early Spring and JVM processes can resolve it
                    System.setProperty(key, val);
                }
            }
            System.out.println("[DotenvLoader] Successfully loaded " + envMap.size() + " properties from " + envPath);
        } catch (Exception ex) {
            System.err.println("[DotenvLoader] Failed to read .env file at " + envPath + ": " + ex.getMessage());
        }

        return envMap;
    }

    public static Path findDotenvPath() {
        String userDir = System.getProperty("user.dir", ".");
        Path[] candidates = new Path[]{
                Path.of(".env"),
                Path.of("../.env"),
                Path.of(userDir, ".env"),
                Path.of(userDir, "../.env"),
                Path.of("backend/.env"),
                Path.of("../../.env")
        };

        for (Path p : candidates) {
            try {
                if (Files.isRegularFile(p)) {
                    return p.toAbsolutePath().normalize();
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}
