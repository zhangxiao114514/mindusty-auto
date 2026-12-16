package com.example.mindustry.autoplan.planner;

import com.example.mindustry.autoplan.io.LayoutIO;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.type.Block;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Tile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 蓝图注册表与建造计算核心。
 *
 * 版本敏感 API（随 Mindustry 版本可能不同，见 README“兼容性说明”）：
 * - Blocks.get(id) / Blocks.valueOf / Vars.content.block(...)
 * - tile.block、tile.build.rotation
 * - Vars.world.tile(x, y)
 * - Block.buildCost、Block.name、Block.id
 *
 * 所有版本敏感处均已用中文注释标注，升级 Mindustry 版本时按实际签名调整即可。
 */
public class Planner {
    private final Map<String, Blueprint> blueprints = new LinkedHashMap<String, Blueprint>();

    public void register(Blueprint blueprint) {
        if (blueprint == null || blueprint.name() == null || blueprint.name().isEmpty()) {
            return;
        }
        blueprints.put(blueprint.name(), blueprint);
    }

    public Blueprint resolveBlueprint(String name) {
        Blueprint b = blueprints.get(name);
        if (b == null) {
            throw new IllegalArgumentException("未知蓝图: " + name);
        }
        return b;
    }

    public Collection<Blueprint> blueprints() {
        return Collections.unmodifiableCollection(new ArrayList<Blueprint>(blueprints.values()));
    }

    public void clearBlueprints() {
        blueprints.clear();
    }

    public int blueprintCount() {
        return blueprints.size();
    }

    /**
     * 将选区内已有建筑抽取为一张蓝图（相对坐标，可移植到其他地图位置）。
     * 只抓取非空方块（排除 air），记录相对坐标与旋转。
     */
    public Blueprint captureRegion(String name, int x1, int y1, int x2, int y2) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);

        List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                Tile tile = Vars.world.tile(x, y);
                if (tile == null) {
                    continue;
                }
                Block block = tile.block;
                if (block == null || block == mindustry.content.Blocks.air) {
                    continue;
                }
                int rotation = (tile.build != null) ? tile.build.rotation : 0;
                entries.add(new Blueprint.Entry(x - minX, y - minY, blockId(block), rotation));
            }
        }

        Blueprint bp = new Blueprint(name, maxX - minX + 1, maxY - minY + 1, entries);
        register(bp);
        return bp;
    }

    private static String blockId(Block block) {
        String name = block.name;
        return (name != null && !name.isEmpty()) ? name
                : block.getClass().getSimpleName() + "#" + block.id;
    }

    /**
     * 按方块标识符解析 Block 对象。
     * 版本敏感：Blocks.get(id) 在旧版本中可能不存在，可改用 Blocks.valueOf / Vars.content.block(...)。
     */
    public Block resolveBlock(String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        Block block;
        try {
            block = Blocks.get(id); // 版本敏感
        } catch (Throwable t) {
            block = null;
        }
        if (block == null) {
            try {
                block = Blocks.valueOf(id); // 旧版备选
            } catch (Throwable t) {
                block = null;
            }
        }
        if (block == null) {
            try {
                block = Vars.content.block(id); // 另一版本备选
            } catch (Throwable t) {
                block = null;
            }
        }
        if (block == null) {
            throw new IllegalArgumentException("未知方块: " + id);
        }
        return block;
    }

    /**
     * 计算一组建造计划的总造价（按每个方块 buildCost 累加）。
     */
    public List<ItemStack> totalCost(Collection<BuildPlan> plans) {
        Map<Item, Long> cost = new HashMap<Item, Long>();
        for (BuildPlan p : plans) {
            Block block = resolveBlock(p.blockId);
            if (block == null) {
                continue;
            }
            ItemStack[] costs = block.buildCost;
            if (costs == null) {
                continue;
            }
            for (ItemStack stack : costs) {
                if (stack == null || stack.item == null) {
                    continue;
                }
                Long prev = cost.get(stack.item);
                cost.put(stack.item, (prev == null ? 0L : prev) + stack.amount);
            }
        }

        List<ItemStack> result = new ArrayList<ItemStack>();
        for (Map.Entry<Item, Long> e : cost.entrySet()) {
            result.add(new ItemStack(e.getKey(), e.getValue().intValue()));
        }
        return result;
    }

    /**
     * 计算单张蓝图的总造价。
     */
    public List<ItemStack> totalCost(Blueprint blueprint) {
        if (blueprint == null) {
            return new ArrayList<ItemStack>();
        }
        return blueprint.totalCost(this);
    }

    /* 待建标记（供 BuildQueue 用） */
    private final java.util.Set<String> pending = new java.util.HashSet<String>();

    public void markPending(int x, int y) {
        pending.add(x + "," + y);
    }

    public void clearPending(int x, int y) {
        pending.remove(x + "," + y);
    }

    public boolean isPending(int x, int y) {
        return pending.contains(x + "," + y);
    }

    public void clearAllPending() {
        pending.clear();
    }

    /**
     * 将蓝图旋转 90 度（顺时针）。
     * 返回新的 Blueprint 实例，原蓝图不变。
     */
    public Blueprint rotateBlueprint(Blueprint bp, int times) {
        if (bp == null || times % 4 == 0) {
            return bp;
        }
        times = ((times % 4) + 4) % 4;
        List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
        int w = bp.width();
        int h = bp.height();
        for (Blueprint.Entry e : bp.entries()) {
            int dx = e.dx;
            int dy = e.dy;
            int rot = e.rotation;
            for (int i = 0; i < times; i++) {
                // 90度旋转: (x, y) -> (y, w-1-x)
                int ndx = dy;
                int ndy = w - 1 - dx;
                dx = ndx;
                dy = ndy;
                rot = (rot + 1) % 4;
            }
            entries.add(new Blueprint.Entry(dx, dy, e.blockId, rot));
        }
        int newW = (times % 2 == 0) ? w : h;
        int newH = (times % 2 == 0) ? h : w;
        return new Blueprint(bp.name() + "_rot" + times, newW, newH, entries);
    }

    /**
     * 镜像蓝图（水平/垂直）。
     */
    public Blueprint mirrorBlueprint(Blueprint bp, boolean horizontal, boolean vertical) {
        if (bp == null || (!horizontal && !vertical)) {
            return bp;
        }
        List<Blueprint.Entry> entries = new ArrayList<Blueprint.Entry>();
        int w = bp.width();
        int h = bp.height();
        for (Blueprint.Entry e : bp.entries()) {
            int dx = e.dx;
            int dy = e.dy;
            int rot = e.rotation;
            if (horizontal) {
                dx = w - 1 - dx;
                // 水平镜像需要调整旋转：0<->0, 1<->3, 2<->2, 3<->1
                rot = (rot == 1 || rot == 3) ? (4 - rot) : rot;
            }
            if (vertical) {
                dy = h - 1 - dy;
                // 垂直镜像：0<->2, 1<->1, 2<->0, 3<->3
                rot = (rot == 0 || rot == 2) ? (2 - rot) : rot;
            }
            entries.add(new Blueprint.Entry(dx, dy, e.blockId, rot));
        }
        String suffix = (horizontal ? "_h" : "") + (vertical ? "_v" : "");
        return new Blueprint(bp.name() + suffix, w, h, entries);
    }

    /**
     * 拓扑排序建造顺序：按依赖关系排序（如传送带需先于分拣器、核心需先于周围建筑等）。
     * 这里实现简单的启发式：按方块类型优先级排序（核心 > 发电 > 传送带 > 生产 > 防御 > 其他）。
     * 更完整的实现可构建依赖图（通过相邻格子推断输入输出关系）。
     */
    public List<BuildPlan> optimizeBuildOrder(List<BuildPlan> plans) {
        if (plans == null || plans.isEmpty()) {
            return new ArrayList<BuildPlan>();
        }
        List<BuildPlan> result = new ArrayList<BuildPlan>(plans);
        result.sort((a, b) -> {
            int pa = priority(a.blockId);
            int pb = priority(b.blockId);
            if (pa != pb) {
                return Integer.compare(pa, pb); // 优先级高的先建
            }
            // 同优先级按距离原点排序
            return Integer.compare(a.x * a.x + a.y * a.y, b.x * b.x + b.y * b.y);
        });
        return result;
    }

    private int priority(String blockId) {
        if (blockId == null) {
            return 100;
        }
        String id = blockId.toLowerCase();
        // 核心/指挥中心最优先
        if (id.contains("core") || id.contains("command")) {
            return 0;
        }
        // 发电
        if (id.contains("generator") || id.contains("reactor") || id.contains("solar") || id.contains("panel")) {
            return 10;
        }
        // 资源/钻机
        if (id.contains("drill") || id.contains("extractor") || id.contains("pump")) {
            return 20;
        }
        // 传送带/路由
        if (id.contains("conveyor") || id.contains("router") || id.contains("junction") || id.contains("bridge")) {
            return 30;
        }
        // 存储
        if (id.contains("vault") || id.contains("container") || id.contains("storage")) {
            return 40;
        }
        // 生产/工厂
        if (id.contains("factory") || id.contains("assembler") || id.contains("fabricator") || id.contains("smelter")
                || id.contains("foundry") || id.contains("constructor") || id.contains("crafter")) {
            return 50;
        }
        // 防御
        if (id.contains("turret") || id.contains("wall") || id.contains("mend") || id.contains("shield")
                || id.contains("force")) {
            return 60;
        }
        // 单位工厂
        if (id.contains("factory") && (id.contains("unit") || id.contains("mech") || id.contains("air"))) {
            return 70;
        }
        return 100;
    }

    /**
     * 静态版本供 BuildPhases 使用。
     */
    public static int priorityStatic(String blockId) {
        if (blockId == null) {
            return 100;
        }
        String id = blockId.toLowerCase();
        if (id.contains("core") || id.contains("command")) {
            return 0;
        }
        if (id.contains("generator") || id.contains("reactor") || id.contains("solar") || id.contains("panel")) {
            return 10;
        }
        if (id.contains("drill") || id.contains("extractor") || id.contains("pump")) {
            return 20;
        }
        if (id.contains("conveyor") || id.contains("router") || id.contains("junction") || id.contains("bridge")) {
            return 30;
        }
        if (id.contains("vault") || id.contains("container") || id.contains("storage")) {
            return 40;
        }
        if (id.contains("factory") || id.contains("assembler") || id.contains("fabricator") || id.contains("smelter")
                || id.contains("foundry") || id.contains("constructor") || id.contains("crafter")) {
            return 50;
        }
        if (id.contains("turret") || id.contains("wall") || id.contains("mend") || id.contains("shield")
                || id.contains("force")) {
            return 60;
        }
        if (id.contains("factory") && (id.contains("unit") || id.contains("mech") || id.contains("air"))) {
            return 70;
        }
        return 100;
    }

    /**
     * 筛选可建造单元（具有构造能力且同阵营）。
     */
    public java.util.List<mindustry.entities.units.Unit> findConstructors(mindustry.world.Tile target) {
        java.util.List<mindustry.entities.units.Unit> builders = new java.util.ArrayList<mindustry.entities.units.Unit>();
        try {
            for (mindustry.entities.units.Unit unit : Vars.world.units) {
                if (unit == null || unit.team == null) {
                    continue;
                }
                if (Vars.player == null || unit.team != Vars.player.team) {
                    continue;
                }
                // 检查单元类型是否可建造
                if (unit.type != null && unit.type.construct) {
                    builders.add(unit);
                }
            }
            // 按距离目标排序
            float tx = target.x * Vars.tilesize;
            float ty = target.y * Vars.tilesize;
            builders.sort((u1, u2) -> Float.compare(u1.dst(tx, ty), u2.dst(tx, ty)));
        } catch (Throwable t) {
            System.err.println("[AutoPlanner] 筛选建造单元失败: " + t.getMessage());
        }
        return builders;
    }

    /**
     * 将蓝图按优先级分阶段（相同优先级为一阶段）。
     * 返回 List<List<BuildPlan>>，每个内层列表为一阶段，按顺序依次建造。
     */
    public List<List<BuildPlan>> splitIntoPhases(Blueprint bp, mindustry.world.Tile anchor) {
        if (bp == null || anchor == null) {
            return new ArrayList<List<BuildPlan>>();
        }
        List<BuildPlan> allPlans = new ArrayList<BuildPlan>();
        for (Blueprint.Entry e : bp.entries()) {
            int x = anchor.x + e.dx;
            int y = anchor.y + e.dy;
            allPlans.add(new BuildPlan(x, y, e.blockId, e.rotation));
        }
        // 按优先级分组
        Map<Integer, List<BuildPlan>> groups = new LinkedHashMap<Integer, List<BuildPlan>>();
        for (BuildPlan p : allPlans) {
            int pri = priority(p.blockId);
            if (!groups.containsKey(pri)) {
                groups.put(pri, new ArrayList<BuildPlan>());
            }
            groups.get(pri).add(p);
        }
        // 转为 List<List<BuildPlan>>，按优先级从低到高
        List<List<BuildPlan>> phases = new ArrayList<List<BuildPlan>>();
        for (Map.Entry<Integer, List<BuildPlan>> entry : groups.entrySet()) {
            phases.add(entry.getValue());
        }
        return phases;
    }
}
