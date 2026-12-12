package com.example.mindustry.autoplan.io;

import com.example.mindustry.autoplan.planner.Blueprint;

import mindustry.Vars;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 蓝图的轻量 JSON 读写（无外部依赖）。
 *
 * 保存路径：<用户目录>/.mindustry/mods/autoplan/blueprints/<名称>.json
 * 文件格式：
 *   {"name":"my-base","width":21,"height":21,"entries":[
 *     {"dx":0,"dy":0,"blockId":"mech-conveyor","rotation":0}, ...]}
 */
public class LayoutIO {
    private static final String MOD_DIR_NAME = "mods";
    private static final String BLUEPRINT_SUBDIR = "autoplan/blueprints";

    private static File baseDir() {
        String home = System.getProperty("user.home");
        return new File(new File(home, ".mindustry"), MOD_DIR_NAME);
    }

    public static File blueprintsDir() {
        File dir = new File(baseDir(), BLUEPRINT_SUBDIR);
        if (!dir.exists()) {
            if (!dir.mkdirs()) {
                System.err.println("[AutoPlanner] 无法创建蓝图目录: " + dir.getAbsolutePath());
            }
        }
        return dir;
    }

    public static File fileFor(String name) {
        return new File(blueprintsDir(), sanitize(name) + ".json");
    }

    /**
     * 保存蓝图（覆盖写入）。
     */
    public static void save(Blueprint blueprint) {
        if (blueprint == null) {
            System.err.println("[AutoPlanner] 保存失败：蓝图为 null");
            return;
        }
        File f = fileFor(blueprint.name());
        BufferedWriter w = null;
        try {
            w = new BufferedWriter(new FileWriter(f));
            w.write("{");
            w.newLine();
            w.write("  \"name\": \"" + escape(blueprint.name()) + "\",");
            w.newLine();
            w.write("  \"width\": " + blueprint.width() + ",");
            w.newLine();
            w.write("  \"height\": " + blueprint.height() + ",");
            w.newLine();
            w.write("  \"entries\": [");
            w.newLine();
            List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>(blueprint.entries());
            for (int i = 0; i < entries.size(); i++) {
                Blueprint.Entry e = entries.get(i);
                w.write("    {\"dx\": " + e.dx + ", \"dy\": " + e.dy + ", \"blockId\": \""
                        + escape(e.blockId) + "\", \"rotation\": " + e.rotation + "}");
                if (i < entries.size() - 1) {
                    w.write(",");
                }
                w.newLine();
            }
            w.write("  ]");
            w.newLine();
            w.write("}");
            w.newLine();
            System.out.println("[AutoPlanner] 蓝图已保存: " + f.getAbsolutePath() + " (" + entries.size() + " 个条目)");
        } catch (IOException ex) {
            System.err.println("[AutoPlanner] 保存蓝图失败: " + ex.getMessage());
        } finally {
            if (w != null) {
                try {
                    w.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * 加载蓝图，找不到则返回 null。
     */
    public static Blueprint load(String name) {
        File f = fileFor(name);
        if (!f.exists()) {
            System.out.println("[AutoPlanner] 找不到蓝图文件: " + f.getAbsolutePath());
            return null;
        }
        BufferedReader r = null;
        try {
            StringBuilder sb = new StringBuilder();
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line);
            }
            Blueprint bp = parse(sb.toString());
            if (bp != null) {
                System.out.println("[AutoPlanner] 蓝图已加载: " + name + " (" + bp.size() + " 个条目)");
            }
            return bp;
        } catch (IOException ex) {
            System.err.println("[AutoPlanner] 加载蓝图失败: " + ex.getMessage());
            return null;
        } finally {
            if (r != null) {
                try {
                    r.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /**
     * 列出所有已保存的蓝图名称。
     */
    public static String[] listSaved() {
        File dir = blueprintsDir();
        File[] files = dir.listFiles();
        if (files == null) {
            return new String[0];
        }
        List<String> names = new ArrayList<String>();
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".json")) {
                names.add(f.getName().substring(0, f.getName().length() - 5));
            }
        }
        return names.toArray(new String[0]);
    }

    private static Blueprint parse(String json) {
        try {
            int nameIdx = json.indexOf("\"name\"");
            int widthIdx = json.indexOf("\"width\"");
            int heightIdx = json.indexOf("\"height\"");
            int entriesIdx = json.indexOf("\"entries\"");

            String name = extractString(json, nameIdx);
            int width = extractInt(json, widthIdx, 0);
            int height = extractInt(json, heightIdx, 0);

            List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
            int arrStart = json.indexOf("[", entriesIdx);
            int arrEnd = json.lastIndexOf("]");
            if (arrStart > 0 && arrEnd > arrStart) {
                String inner = json.substring(arrStart + 1, arrEnd);
                // 按 "{" 分割每个条目
                String[] parts = inner.split("\\}");
                for (String part : parts) {
                    if (part.trim().isEmpty() || part.trim().equals(",") || part.trim().equals("[")) {
                        continue;
                    }
                    int dx = extractInt(part, part.indexOf("\"dx\""), 0);
                    int dy = extractInt(part, part.indexOf("\"dy\""), 0);
                    String blockId = extractString(part, part.indexOf("\"blockId\""));
                    int rotation = extractInt(part, part.indexOf("\"rotation\""), 0);
                    entries.add(new Blueprint.Entry(dx, dy, blockId, rotation));
                }
            }
            return new Blueprint(name, width, height, entries);
        } catch (Exception e) {
            System.err.println("[AutoPlanner] 解析蓝图 JSON 失败: " + e.getMessage());
            return null;
        }
    }

    private static String extractString(String json, int keyIdx) {
        if (keyIdx < 0) {
            return "";
        }
        int colon = json.indexOf(":", keyIdx);
        if (colon < 0) {
            return "";
        }
        int start = json.indexOf("\"", colon + 1);
        if (start < 0) {
            return "";
        }
        int end = json.indexOf("\"", start + 1);
        if (end < 0) {
            return "";
        }
        return unescape(json.substring(start + 1, end));
    }

    private static int extractInt(String json, int keyIdx, int def) {
        if (keyIdx < 0) {
            return def;
        }
        int colon = json.indexOf(":", keyIdx);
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

    private static String unescape(String v) {
        if (v == null) {
            return null;
        }
        v = v.trim();
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }

    private static String escape(String v) {
        if (v == null) {
            return "";
        }
        return v.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static int parseInt(String v, int def) {
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String sanitize(String name) {
        return name.replace("/", "_").replace("\\", "_").replace(":", "_")
                .replace("..", "_").replace("*", "_").replace("?", "_");
    }
}
