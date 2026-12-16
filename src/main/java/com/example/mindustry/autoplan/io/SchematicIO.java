package com.example.mindustry.autoplan.io;

import com.example.mindustry.autoplan.planner.Blueprint;
import com.example.mindustry.autoplan.planner.Planner;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.type.Block;
import mindustry.world.Tile;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Mindustry 原版 Schematic (.msch) 格式导入导出。
 * 格式参考：Mindustry 源码 io.github.mindustry.world.Schematics
 * {
 *   "name": "base",
 *   "width": 10,
 *   "height": 10,
 *   "tiles": [
 *     {"x": 0, "y": 0, "block": "copper-wall", "rotation": 0, "config": {}}
 *   ]
 * }
 */
public class SchematicIO {
    private static final String SCHEMATIC_DIR = "schematics";

    private static File schematicDir() {
        String home = System.getProperty("user.home");
        File dir = new File(new File(new File(home, ".mindustry"), "mods"), "autoplan/" + SCHEMATIC_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static File fileFor(String name) {
        return new File(schematicDir(), sanitize(name) + ".msch");
    }

    /**
     * 导出为原版 .msch 格式（可被游戏内 Schematic 工具直接读取）。
     */
    public static void export(Blueprint bp, Planner planner) {
        if (bp == null) {
            System.err.println("[AutoPlanner] 导出失败：蓝图为 null");
            return;
        }
        File f = fileFor(bp.name() + "_export");
        BufferedWriter w = null;
        try {
            w = new BufferedWriter(new FileWriter(f));
            w.write("{");
            w.newLine();
            w.write("  \"name\": \"" + escape(bp.name()) + "\",");
            w.newLine();
            w.write("  \"width\": " + bp.width() + ",");
            w.newLine();
            w.write("  \"height\": " + bp.height() + ",");
            w.newLine();
            w.write("  \"tiles\": [");
            w.newLine();

            List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>(bp.entries());
            for (int i = 0; i < entries.size(); i++) {
                Blueprint.Entry e = entries.get(i);
                Block block = planner.resolveBlock(e.blockId);
                String blockName = (block != null && block.name != null) ? block.name : e.blockId;

                w.write("    {\"x\": " + e.dx + ", \"y\": " + e.dy
                        + ", \"block\": \"" + escape(blockName) + "\", \"rotation\": " + e.rotation + "}");
                if (i < entries.size() - 1) {
                    w.write(",");
                }
                w.newLine();
            }
            w.write("  ]");
            w.newLine();
            w.write("}");
            w.newLine();
            System.out.println("[AutoPlanner] 已导出 Schematic: " + f.getAbsolutePath() + " (" + entries.size() + " 个方块)");
        } catch (IOException ex) {
            System.err.println("[AutoPlanner] 导出 Schematic 失败: " + ex.getMessage());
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
     * 从 .msch 文件导入为 Blueprint。
     */
    public static Blueprint importSchematic(String name, Planner planner) {
        File f = fileFor(name);
        if (!f.exists()) {
            // 尝试不加 _export 后缀
            f = new File(schematicDir(), sanitize(name) + ".msch");
            if (!f.exists()) {
                System.out.println("[AutoPlanner] 找不到 Schematic 文件: " + f.getAbsolutePath());
                return null;
            }
        }
        BufferedReader r = null;
        try {
            StringBuilder sb = new StringBuilder();
            r = new BufferedReader(new FileReader(f));
            String line;
            while ((line = r.readLine()) != null) {
                sb.append(line);
            }
            return parseSchematic(sb.toString(), name, planner);
        } catch (IOException ex) {
            System.err.println("[AutoPlanner] 导入 Schematic 失败: " + ex.getMessage());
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
     * 列出所有 .msch 文件。
     */
    public static String[] listSchematics() {
        File dir = schematicDir();
        File[] files = dir.listFiles();
        if (files == null) {
            return new String[0];
        }
        List<String> names = new ArrayList<String>();
        for (File f : files) {
            if (f.isFile() && f.getName().endsWith(".msch")) {
                String name = f.getName();
                if (name.length() > 5) {
                    names.add(name.substring(0, name.length() - 5));
                }
            }
        }
        return names.toArray(new String[0]);
    }

    private static Blueprint parseSchematic(String json, String name, Planner planner) {
        try {
            int nameIdx = json.indexOf("\"name\"");
            int widthIdx = json.indexOf("\"width\"");
            int heightIdx = json.indexOf("\"height\"");
            int tilesIdx = json.indexOf("\"tiles\"");

            String schematicName = extractString(json, nameIdx);
            if (schematicName == null || schematicName.isEmpty()) {
                schematicName = name;
            }
            int width = extractInt(json, widthIdx, 0);
            int height = extractInt(json, heightIdx, 0);

            List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
            int arrStart = json.indexOf("[", tilesIdx);
            int arrEnd = json.lastIndexOf("]");
            if (arrStart > 0 && arrEnd > arrStart) {
                String inner = json.substring(arrStart + 1, arrEnd);
                String[] parts = inner.split("\\}");
                for (String part : parts) {
                    if (part.trim().isEmpty() || part.trim().equals(",") || part.trim().equals("[")) {
                        continue;
                    }
                    int x = extractInt(part, part.indexOf("\"x\""), 0);
                    int y = extractInt(part, part.indexOf("\"y\""), 0);
                    String blockName = extractString(part, part.indexOf("\"block\""));
                    int rotation = extractInt(part, part.indexOf("\"rotation\""), 0);

                    // 解析 block 名称到内部 ID（如果需要）
                    String blockId = blockName;
                    try {
                        Block block = planner.resolveBlock(blockName);
                        if (block != null && block.name != null) {
                            blockId = block.name;
                        }
                    } catch (Throwable ignored) {
                    }

                    entries.add(new Blueprint.Entry(x, y, blockId, rotation));
                }
            }
            return new Blueprint(schematicName, width, height, entries);
        } catch (Exception e) {
            System.err.println("[AutoPlanner] 解析 Schematic 失败: " + e.getMessage());
            return null;
        }
    }

    // 复用 LayoutIO 的工具方法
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

    private static String sanitize(String name) {
        return name.replace("/", "_").replace("\\", "_").replace(":", "_")
                .replace("..", "_").replace("*", "_").replace("?", "_");
    }
}
