package com.example.mindustry.autoplan.input;

import com.example.mindustry.autoplan.io.LayoutIO;
import com.example.mindustry.autoplan.planner.Blueprint;
import com.example.mindustry.autoplan.planner.BuildQueue;
import com.example.mindustry.autoplan.planner.Planner;
import com.example.mindustry.autoplan.planner.Region;

import java.util.Collection;

/**
 * 规划工具：管理选区、蓝图的保存/加载/列出，并把蓝图排入建造队列。
 */
public class PlanTool {
    private final Planner planner;
    private final BuildQueue queue;

    private Integer x1;
    private Integer y1;
    private Integer x2;
    private Integer y2;

    public PlanTool(Planner planner, BuildQueue queue) {
        this.planner = planner;
        this.queue = queue;
    }

    public void select(int x1, int y1, int x2, int y2) {
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
        System.out.println("[AutoPlanner] 选区已设定: (" + x1 + "," + y1 + ") - (" + x2 + "," + y2 + ")");
    }

    public boolean hasRegion() {
        return x1 != null && y1 != null && x2 != null && y2 != null;
    }

    public Region getRegion() {
        if (!hasRegion()) {
            return null;
        }
        return new Region(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2));
    }

    public void saveBlueprint(String name) {
        if (!hasRegion()) {
            msg("未设定选区，先用 /ap sel <x1> <y1> <x2> <y2>");
            return;
        }
        Blueprint bp = planner.captureRegion(name, x1, y1, x2, y2);
        LayoutIO.save(bp);
        msg("蓝图已保存: " + name + " (" + bp.size() + " 个方块，" + bp.width() + "x" + bp.height() + ")");
    }

    public void loadBlueprintIntoRegion(String name) {
        Blueprint bp = LayoutIO.load(name);
        if (bp == null) {
            msg("找不到蓝图: " + name);
            return;
        }
        planner.register(bp);
        msg("蓝图已加载: " + name + "，用 /ap apply " + name + " 排入建造队列");
    }

    public void listBlueprints() {
        Collection<Blueprint> list = planner.blueprints();
        if (list.isEmpty()) {
            msg("暂无蓝图");
            return;
        }
        msg("已保存蓝图:");
        for (Blueprint bp : list) {
            msg("  - " + bp.name() + " (" + bp.width() + "x" + bp.height() + ", " + bp.size() + " 方块)");
        }
    }

    public void clear() {
        x1 = y1 = x2 = y2 = null;
        msg("选区已清空");
    }

    /**
     * 把指定名称的蓝图以选区中心为锚点排入建造队列。
     */
    public void apply(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        Region region = getRegion();
        TileAnchor anchor = (region != null) ? region.centerTile() : null;
        if (anchor == null) {
            msg("未设定选区，无法确定锚点；先用 /ap sel 设定选区");
            return;
        }
        queue.plan(anchor.tile, bp);
        msg("已排入建造队列: " + name + "，共 " + bp.size() + " 项（当前队列 " + queue.size() + "）");
    }

    private void msg(String text) {
        System.out.println("[AutoPlanner] " + text);
    }

    /** Region.centerTile() 可能返回 null（越界），用于封装。 */
    private static class TileAnchor {
        final mindustry.world.Tile tile;

        TileAnchor(mindustry.world.Tile tile) {
            this.tile = tile;
        }
    }
}
