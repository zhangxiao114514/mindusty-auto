package com.example.mindustry.autoplan.planner;

import mindustry.type.Item;
import mindustry.type.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 建筑蓝图：相对坐标的方块列表，可保存到磁盘并重复套用。
 * 每条 Entry 记录相对锚点的偏移、方块 id 与放置旋转。
 */
public class Blueprint {
    public static class Entry {
        public final int dx;          // 相对锚点的 X 偏移（瓦片）
        public final int dy;          // 相对锚点的 Y 偏移（瓦片）
        public final String blockId;  // 方块标识符（如 "mech-conveyor"）
        public final int rotation;    // 放置旋转（0/1/2/3）

        public Entry(int dx, int dy, String blockId, int rotation) {
            this.dx = dx;
            this.dy = dy;
            this.blockId = blockId;
            this.rotation = rotation;
        }

        @Override
        public String toString() {
            return "(" + dx + "," + dy + ")" + blockId + " rot=" + rotation;
        }
    }

    private final String name;
    private final int width;
    private final int height;
    private final List<Entry> entries;

    public Blueprint(String name, int width, int height, List<Entry> entries) {
        this.name = name;
        this.width = width;
        this.height = height;
        this.entries = (entries == null) ? new ArrayList<Entry>() : new ArrayList<Entry>(entries);
    }

    public String name() {
        return name;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public int size() {
        return entries.size();
    }

    /**
     * 计算这张蓝图的总造价（按每个方块 buildCost 累加）。
     * 返回不可变列表副本，供调用方按需使用。
     */
    public List<ItemStack> totalCost(Planner planner) {
        List<ItemStack> result = new ArrayList<ItemStack>();
        java.util.Map<Item, Long> cost = new java.util.HashMap<Item, Long>();
        for (Entry e : entries) {
            mindustry.type.Block block = planner.resolveBlock(e.blockId);
            if (block == null) {
                continue;
            }
            mindustry.type.ItemStack[] costs = block.buildCost;
            if (costs == null) {
                continue;
            }
            for (mindustry.type.ItemStack stack : costs) {
                if (stack == null || stack.item == null) {
                    continue;
                }
                Long prev = cost.get(stack.item);
                cost.put(stack.item, (prev == null ? 0L : prev) + stack.amount);
            }
        }
        for (java.util.Map.Entry<Item, Long> e : cost.entrySet()) {
            result.add(new ItemStack(e.getKey(), e.getValue().intValue()));
        }
        return Collections.unmodifiableList(result);
    }
}
