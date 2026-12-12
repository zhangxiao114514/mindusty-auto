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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
}
