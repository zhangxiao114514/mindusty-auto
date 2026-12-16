package com.example.mindustry.autoplan.io;

import com.example.mindustry.autoplan.render.GhostRenderer;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

/**
 * Mod 配置文件管理 (JSON)。
 * 保存路径：~/.mindustry/mods/autoplan/config.json
 */
public class ConfigIO {
    private static final File CONFIG_FILE;

    static {
        String home = System.getProperty("user.home");
        CONFIG_FILE = new File(new File(new File(home, ".mindustry"), "mods"), "autoplan/config.json");
        if (!CONFIG_FILE.getParentFile().exists()) {
            CONFIG_FILE.getParentFile().mkdirs();
        }
    }

    // 默认配置
    public float ghostR = 0.0f;
    public float ghostG = 1.0f;
    public float ghostB = 0.0f;
    public float ghostA = 0.35f;

    public boolean resourceCheckMode = false; // 仅在材料充足时建造
    public int maxBuildersPerTile = 1; // 每个目标最多派遣单元数
    public boolean autoOptimizeQueue = true; // 自动优化建造顺序
    public boolean phaseModeDefault = false; // 默认使用分阶段建造

    public ConfigIO() {
    }

    public static ConfigIO load() {
        if (!CONFIG_FILE.exists()) {
            ConfigIO config = new ConfigIO();
            config.save();
            return config;
        }
        BufferedReader r = null;
        try {
            StringBuilder sb = new StringBuilder();
            r = new BufferedReader(new FileReader(CONFIG_FILE));
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line);
            }
            return parse(sb.toString());
        } catch (IOException ex) {
            System.err.println("[AutoPlanner] 读取配置失败: " + ex.getMessage());
            return new ConfigIO();
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void save() {
        BufferedWriter w = null;
        try {
            w = new BufferedWriter(new FileWriter(CONFIG_FILE));
            w.write("{");
            w.newLine();
            w.write("  \"ghostR\": " + ghostR + ",");
            w.newLine();
            w.write("  \"ghostG\": " + ghostG + ",");
            w.newLine();
            w.write("  \"ghostB\": " + ghostB + ",");
            w.newLine();
            w.write("  \"ghostA\": " + ghostA + ",");
            w.newLine();
            w.write("  \"resourceCheckMode\": " + resourceCheckMode + ",");
            w.newLine();
            w.write("  \"maxBuildersPerTile\": " + maxBuildersPerTile + ",");
            w.newLine();
            w.write("  \"autoOptimizeQueue\": " + autoOptimizeQueue + ",");
            w.newLine();
            w.write("  \"phaseModeDefault\": " + phaseModeDefault);
            w.newLine();
            w.write("}");
            w.newLine();
        } catch (IOException ex) {
            System.err.println("[AutoPlanner] 保存配置失败: " + ex.getMessage());
        } finally {
            if (w != null) {
                try {
                    w.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void applyToGhostRenderer(GhostRenderer renderer) {
        // 通过反射或公开 setter 应用颜色
        try {
            java.lang.reflect.Field rField = GhostRenderer.class.getDeclaredField("GHOST_R");
            java.lang.reflect.Field gField = GhostRenderer.class.getDeclaredField("GHOST_G");
            java.lang.reflect.Field bField = GhostRenderer.class.getDeclaredField("GHOST_B");
            java.lang.reflect.Field aField = GhostRenderer.class.getDeclaredField("GHOST_A");
            rField.setAccessible(true);
            gField.setAccessible(true);
            bField.setAccessible(true);
            aField.setAccessible(true);
            rField.setFloat(renderer, ghostR);
            gField.setFloat(renderer, ghostG);
            bField.setFloat(renderer, ghostB);
            aField.setFloat(renderer, ghostA);
        } catch (Throwable t) {
            System.err.println("[AutoPlanner] 应用幽灵颜色配置失败: " + t.getMessage());
        }
    }

    private static ConfigIO parse(String json) {
        ConfigIO config = new ConfigIO();
        try {
            config.ghostR = extractFloat(json, "ghostR", 0.0f);
            config.ghostG = extractFloat(json, "ghostG", 1.0f);
            config.ghostB = extractFloat(json, "ghostB", 0.0f);
            config.ghostA = extractFloat(json, "ghostA", 0.35f);
            config.resourceCheckMode = extractBoolean(json, "resourceCheckMode", false);
            config.maxBuildersPerTile = extractInt(json, "maxBuildersPerTile", 1);
            config.autoOptimizeQueue = extractBoolean(json, "autoOptimizeQueue", true);
            config.phaseModeDefault = extractBoolean(json, "phaseModeDefault", false);
        } catch (Exception e) {
            System.err.println("[AutoPlanner] 解析配置失败: " + e.getMessage());
        }
        return config;
    }

    private static float extractFloat(String json, String key, float def) {
        int idx = json.indexOf("\"" + key + "\"");
        if (idx < 0) {
            return def;
        }
        int colon = json.indexOf(":", idx);
        if (colon < 0) {
            return def;
        }
        int start = colon + 1;
        while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '\n'
                || json.charAt(start) == '\r' || json.charAt(start) == '\t')) {
            start++;
        }
        int end = start;
        while (end < json.length() && (Character.isDigit(json.charAt(end))
                || json.charAt(end) == '.' || json.charAt(end) == '-')) {
            end++;
        }
        if (start == end) {
            return def;
        }
        try {
            return Float.parseFloat(json.substring(start, end));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean extractBoolean(String json, String key, boolean def) {
        int idx = json.indexOf("\"" + key + "\"");
        if (idx < 0) {
            return def;
        }
        int colon = json.indexOf(":", idx);
        if (colon < 0) {
            return def;
        }
        int start = colon + 1;
        while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '\n'
                || json.charAt(start) == '\r' || json.charAt(start) == '\t')) {
            start++;
        }
        if (start + 4 <= json.length() && json.substring(start, start + 4).equalsIgnoreCase("true")) {
            return true;
        }
        if (start + 5 <= json.length() && json.substring(start, start + 5).equalsIgnoreCase("false")) {
            return false;
        }
        return def;
    }

    private static int extractInt(String json, String key, int def) {
        int idx = json.indexOf("\"" + key + "\"");
        if (idx < 0) {
            return def;
        }
        int colon = json.indexOf(":", idx);
        if (colon < 0) {
            return def;
        }
        int start = colon + 1;
        while (start < json.length() && (json.charAt(start) == ' ' || json.charAt(start) == '\n'
                || json.charAt(start) == '\r' || json.charAt(start) == '\t')) {
            start++;
        }
        int end = start;
        while (end < json.length() && Character.isDigit(json.charAt(end))) {
            end++;
        }
        if (start == end) {
            return def;
        }
        try {
            return Integer.parseInt(json.substring(start, end));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
