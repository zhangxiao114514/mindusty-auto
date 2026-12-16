package com.example.mindustry.autoplan.input;

import com.example.mindustry.autoplan.io.LayoutIO;
import com.example.mindustry.autoplan.planner.Blueprint;
import com.example.mindustry.autoplan.planner.BuildPlan;
import com.example.mindustry.autoplan.planner.BuildQueue;
import com.example.mindustry.autoplan.planner.Planner;
import com.example.mindustry.autoplan.planner.Region;

import mindustry.Vars;
import mindustry.type.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 规划工具：管理选区、蓝图的保存/加载/列出，并把蓝图排入建造队列。
 * 新增：旋转/镜像、造价预估、撤销重做、建造单元查看。
 */
public class PlanTool {
    private final Planner planner;
    private final BuildQueue queue;

    private Integer x1;
    private Integer y1;
    private Integer x2;
    private Integer y2;

    // 撤销/重做栈
    private final List<SelectionState> undoStack = new ArrayList<SelectionState>();
    private final List<SelectionState> redoStack = new ArrayList<SelectionState>();

    private static class SelectionState {
        final Integer x1, y1, x2, y2;

        SelectionState(Integer x1, Integer y1, Integer x2, Integer y2) {
            this.x1 = x1;
            this.y1 = y1;
            this.x2 = x2;
            this.y2 = y2;
        }
    }

    public PlanTool(Planner planner, BuildQueue queue) {
        this.planner = planner;
        this.queue = queue;
    }

    public void select(int x1, int y1, int x2, int y2) {
        pushUndo();
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
        redoStack.clear();
        System.out.println("[AutoPlanner] 选区已设定: (" + x1 + "," + y1 + ") - (" + x2 + "," + y2 + ")");
    }

    private void pushUndo() {
        if (x1 != null && y1 != null && x2 != null && y2 != null) {
            undoStack.add(new SelectionState(x1, y1, x2, y2));
            // 限制栈大小
            if (undoStack.size() > 20) {
                undoStack.remove(0);
            }
        }
    }

    public void undo() {
        if (undoStack.isEmpty()) {
            msg("无可撤销操作");
            return;
        }
        SelectionState current = new SelectionState(x1, y1, x2, y2);
        redoStack.add(current);
        SelectionState prev = undoStack.remove(undoStack.size() - 1);
        x1 = prev.x1;
        y1 = prev.y1;
        x2 = prev.x2;
        y2 = prev.y2;
        msg("已撤销: (" + x1 + "," + y1 + ") - (" + x2 + "," + y2 + ")");
    }

    public void redo() {
        if (redoStack.isEmpty()) {
            msg("无可重做操作");
            return;
        }
        SelectionState current = new SelectionState(x1, y1, x2, y2);
        undoStack.add(current);
        SelectionState next = redoStack.remove(redoStack.size() - 1);
        x1 = next.x1;
        y1 = next.y1;
        x2 = next.x2;
        y2 = next.y2;
        msg("已重做: (" + x1 + "," + y1 + ") - (" + x2 + "," + y2 + ")");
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
        pushUndo();
        x1 = y1 = x2 = y2 = null;
        redoStack.clear();
        msg("选区已清空");
    }

    /**
     * 把指定名称的蓝图以选区中心为锚点排入建造队列。
     */
    public void apply(String name) {
        apply(name, 0, false, false);
    }

    /**
     * 扩展 apply：支持旋转、镜像。
     */
    public void apply(String name, int rotateTimes, boolean mirrorH, boolean mirrorV) {
        Blueprint bp = planner.resolveBlueprint(name);
        if (rotateTimes != 0) {
            bp = planner.rotateBlueprint(bp, rotateTimes);
        }
        if (mirrorH || mirrorV) {
            bp = planner.mirrorBlueprint(bp, mirrorH, mirrorV);
        }
        Region region = getRegion();
        TileAnchor anchor = (region != null) ? region.centerTile() : null;
        if (anchor == null) {
            msg("未设定选区，无法确定锚点；先用 /ap sel 设定选区");
            return;
        }
        queue.plan(anchor.tile, bp);
        String suffix = "";
        if (rotateTimes != 0) {
            suffix += " 旋转" + (rotateTimes * 90) + "°";
        }
        if (mirrorH) {
            suffix += " 水平镜像";
        }
        if (mirrorV) {
            suffix += " 垂直镜像";
        }
        msg("已排入建造队列: " + name + suffix + "，共 " + bp.size() + " 项（当前队列 " + queue.size() + "）");
    }

    /**
     * 预估蓝图造价。
     */
    public void estimateCost(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        List<ItemStack> cost = planner.totalCost(bp);
        if (cost.isEmpty()) {
            msg("蓝图 " + name + " 造价: 无（可能是空蓝图或方块无造价）");
            return;
        }
        msg("蓝图 " + name + " 造价预估:");
        for (ItemStack stack : cost) {
            msg("  " + stack.item.name + ": " + stack.amount);
        }
    }

    /**
     * 查看当前可用的建造单元。
     */
    public void listBuilders() {
        if (!hasRegion()) {
            msg("未设定选区，无法查找建造单元");
            return;
        }
        Region region = getRegion();
        TileAnchor anchor = region.centerTile();
        if (anchor == null) {
            msg("选区中心越界");
            return;
        }
        List<mindustry.entities.units.Unit> builders = planner.findConstructors(anchor.tile);
        if (builders.isEmpty()) {
            msg("未找到可用建造单元（需同阵营且具备构造能力）");
            return;
        }
        msg("可用建造单元 (" + builders.size() + " 个):");
        for (int i = 0; i < Math.min(builders.size(), 10); i++) {
            mindustry.entities.units.Unit u = builders.get(i);
            float d = u.dst(anchor.tile.x * Vars.tilesize, anchor.tile.y * Vars.tilesize);
            msg("  " + (i + 1) + ". " + u.type.name + " (距离: " + (int) d + "px, 生命: " + (int) u.health + "/" + (int) u.maxHealth + ")");
        }
        if (builders.size() > 10) {
            msg("  ... 等共 " + builders.size() + " 个");
        }
    }

    /**
     * 优化当前队列建造顺序。
     */
    public void optimizeQueue() {
        List<BuildPlan> plans = queue.snapshot();
        if (plans.isEmpty()) {
            msg("队列为空，无需优化");
            return;
        }
        List<BuildPlan> optimized = planner.optimizeBuildOrder(plans);
        queue.cancel();
        queue.plan(optimized);
        msg("队列已优化，共 " + optimized.size() + " 项");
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
