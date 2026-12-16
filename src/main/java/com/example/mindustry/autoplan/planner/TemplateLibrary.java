package com.example.mindustry.autoplan.planner;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 模板库：预设常见基地布局模板。
 * 用户可通过 /ap template <名称> 快速生成标准布局。
 */
public class TemplateLibrary {
    private static final Map<String, Template> templates = new HashMap<String, Template>();

    static {
        registerDefaults();
    }

    private static void registerDefaults() {
        // 核心防御圈
        register(new Template("core-defense", "核心防御圈", 
            "核心周围 8 方向各放一墙 + 1 炮塔，适合早期防守",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    // 核心位置 (0,0) 留空，由玩家放置
                    // 8 方向：墙 + 炮塔
                    int[][] dirs = {{0,1},{1,1},{1,0},{1,-1},{0,-1},{-1,-1},{-1,0},{-1,1}};
                    for (int i = 0; i < dirs.length; i++) {
                        int dx = dirs[i][0];
                        int dy = dirs[i][1];
                        // 墙
                        entries.add(new Blueprint.Entry(dx, dy, "copper-wall", 0));
                        // 炮塔在墙外侧
                        entries.add(new Blueprint.Entry(dx*2, dy*2, "duo", 0));
                    }
                    return entries;
                }
            }));

        // 简单资源采集线
        register(new Template("resource-line", "资源采集线",
            "钻机 -> 传送带 -> 仓库，直线布局",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    // 假设资源点在左侧，核心在右侧
                    // 钻机
                    entries.add(new Blueprint.Entry(-4, 0, "mechanical-drill", 2));
                    // 传送带
                    for (int i = -3; i <= 1; i++) {
                        entries.add(new Blueprint.Entry(i, 0, "conveyor", 2));
                    }
                    // 仓库
                    entries.add(new Blueprint.Entry(2, 0, "vault", 0));
                    return entries;
                }
            }));

        // 发电阵列
        register(new Template("power-array", "发电阵列",
            "太阳能板/热能发电机阵列 + 电池",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    // 3x3 太阳能板阵列
                    for (int y = -1; y <= 1; y++) {
                        for (int x = -1; x <= 1; x++) {
                            if (x == 0 && y == 0) continue; // 中心留给电池
                            entries.add(new Blueprint.Entry(x, y, "solar-panel", 0));
                        }
                    }
                    // 中心放电池
                    entries.add(new Blueprint.Entry(0, 0, "battery", 0));
                    return entries;
                }
            }));

        // 基础生产线（铜/铅/石墨/钛/硅）
        register(new Template("basic-factory", "基础生产线",
            "冶炼厂 + 分离器 + 传送带，处理 5 种基础矿",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    String[] ores = {"copper", "lead", "graphite", "titanium", "silicon"};
                    String[] factories = {"copper-smelter", "lead-smelter", "graphite-press", "titanium-smelter", "silicon-smelter"};
                    
                    for (int i = 0; i < 5; i++) {
                        int y = i * 3;
                        // 矿石传送带输入
                        entries.add(new Blueprint.Entry(-3, y, "conveyor", 2));
                        // 冶炼厂
                        entries.add(new Blueprint.Entry(-1, y, factories[i], 2));
                        // 输出传送带
                        entries.add(new Blueprint.Entry(1, y, "conveyor", 2));
                        entries.add(new Blueprint.Entry(2, y, "conveyor", 2));
                        // 仓库
                        entries.add(new Blueprint.Entry(3, y, "vault", 0));
                    }
                    return entries;
                }
            }));

        // 防御塔墙
        register(new Template("turret-wall", "炮塔墙",
            "交替墙+炮塔的直线防御墙，可指定长度",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    // 默认生成 10 段
                    for (int i = 0; i < 10; i++) {
                        entries.add(new Blueprint.Entry(i, 0, "copper-wall", 0));
                        if (i % 2 == 0) {
                            entries.add(new Blueprint.Entry(i, 1, "duo", 3));
                        }
                    }
                    return entries;
                }
            }));

        // 单位工厂群
        register(new Template("unit-factories", "单位工厂群",
            "基础陆军/空军工厂 + 修复塔 + 补给仓库",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    // 地面工厂
                    entries.add(new Blueprint.Entry(-2, -2, "constructor", 2));
                    entries.add(new Blueprint.Entry(0, -2, "constructor", 2));
                    entries.add(new Blueprint.Entry(2, -2, "constructor", 2));
                    // 空军工厂
                    entries.add(new Blueprint.Entry(-2, 2, "air-factory", 2));
                    entries.add(new Blueprint.Entry(0, 2, "air-factory", 2));
                    // 修复塔
                    entries.add(new Blueprint.Entry(2, 2, "mend-projector", 0));
                    // 补给仓库
                    entries.add(new Blueprint.Entry(4, 0, "vault", 0));
                    return entries;
                }
            }));

        // 相位阵列（后期）
        register(new Template("phase-array", "相位传送阵列",
            "相位传送带 + 相位仓库 + 相位源",
            new TemplateGenerator() {
                @Override
                public List<Blueprint.Entry> generate(int cx, int cy) {
                    List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
                    entries.add(new Blueprint.Entry(0, 0, "phase-source", 0));
                    entries.add(new Blueprint.Entry(1, 0, "phase-conveyor", 2));
                    entries.add(new Blueprint.Entry(2, 0, "phase-conveyor", 2));
                    entries.add(new Blueprint.Entry(3, 0, "phase-vault", 0));
                    return entries;
                }
            }));
    }

    public static void register(Template template) {
        if (template != null && template.name != null) {
            templates.put(template.name.toLowerCase(), template);
        }
    }

    public static Template get(String name) {
        if (name == null) return null;
        return templates.get(name.toLowerCase());
    }

    public static List<Template> getAll() {
        return new ArrayList<Template>(templates.values());
    }

    public static String[] getNames() {
        return templates.keySet().toArray(new String[0]);
    }

    public static class Template {
        public final String id;
        public final String name;
        public final String description;
        public final TemplateGenerator generator;

        public Template(String id, String name, String description, TemplateGenerator generator) {
            this.id = id;
            this.name = name;
            this.description = description;
            this.generator = generator;
        }
    }

    public interface TemplateGenerator {
        List<Blueprint.Entry> generate(int cx, int cy);
    }
}
