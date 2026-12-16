package com.example.mindustry.autoplan.input;

import com.example.mindustry.autoplan.io.ConfigIO;
import com.example.mindustry.autoplan.io.LayoutIO;
import com.example.mindustry.autoplan.io.SchematicIO;
import com.example.mindustry.autoplan.planner.Blueprint;
import com.example.mindustry.autoplan.planner.BuildPhases;
import com.example.mindustry.autoplan.planner.BuildPlan;
import com.example.mindustry.autoplan.planner.BuildQueue;
import com.example.mindustry.autoplan.planner.Planner;
import com.example.mindustry.autoplan.planner.Region;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.type.Item;
import mindustry.type.ItemStack;
import mindustry.world.Tile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 规划工具：管理选区、蓝图的保存/加载/列出，并把蓝图排入建造队列。
 * 新增：旋转/镜像、造价预估、撤销重做、建造单元查看、Schematic 导入导出、
 * 图案填充、分阶段建造、资源检查模式、配置管理。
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

    // 配置
    private ConfigIO config;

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
        this.config = ConfigIO.load();
    }

    public ConfigIO getConfig() {
        return config;
    }

    public void reloadConfig() {
        config = ConfigIO.load();
    }

    public void saveConfig() {
        config.save();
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

    // ==================== Schematic 导入导出 ====================

    /**
     * 导出当前蓝图为原版 .msch 格式。
     */
    public void exportSchematic(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        SchematicIO.export(bp, planner);
    }

    /**
     * 从 .msch 文件导入蓝图。
     */
    public void importSchematic(String name) {
        Blueprint bp = SchematicIO.importSchematic(name, planner);
        if (bp == null) {
            msg("导入失败: " + name);
            return;
        }
        planner.register(bp);
        msg("Schematic 已导入为蓝图: " + bp.name() + " (" + bp.size() + " 个方块)");
    }

    /**
     * 列出所有 .msch 文件。
     */
    public void listSchematics() {
        String[] names = SchematicIO.listSchematics();
        if (names.length == 0) {
            msg("暂无 Schematic 文件");
            return;
        }
        msg("Schematic 列表:");
        for (String n : names) {
            msg("  - " + n);
        }
    }

    // ==================== 图案填充工具 ====================

    /**
     * 线性阵列：从起点沿方向重复放置方块。
     * 用法示例: /ap fill line copper-wall 10 0 1 (每隔 1 格放 10 个)
     */
    public void fillLine(String blockId, int count, int dx, int dy, int spacing) {
        if (!hasRegion()) {
            msg("未设定选区，先用 /ap sel");
            return;
        }
        Region region = getRegion();
        TileAnchor anchor = region.centerTile();
        if (anchor == null) {
            msg("选区中心越界");
            return;
        }
        try {
            Block block = planner.resolveBlock(blockId);
            if (block == null) {
                msg("未知方块: " + blockId);
                return;
            }
            List<BuildPlan> plans = new ArrayList<BuildPlan>();
            for (int i = 0; i < count; i++) {
                int x = anchor.tile.x + dx * i * spacing;
                int y = anchor.tile.y + dy * i * spacing;
                Tile tile = Vars.world.tile(x, y);
                if (tile == null) continue;
                if (tile.block != null && tile.block != mindustry.content.Blocks.air) continue;
                plans.add(new BuildPlan(x, y, blockId, 0));
            }
            queue.plan(plans);
            msg("线性阵列已生成: " + plans.size() + " 个 " + blockId);
        } catch (Throwable t) {
            msg("生成失败: " + t.getMessage());
        }
    }

    /**
     * 矩形填充：在选区内按间距网格放置方块。
     */
    public void fillRect(String blockId, int spacingX, int spacingY) {
        if (!hasRegion()) {
            msg("未设定选区，先用 /ap sel");
            return;
        }
        Region region = getRegion();
        try {
            Block block = planner.resolveBlock(blockId);
            if (block == null) {
                msg("未知方块: " + blockId);
                return;
            }
            List<BuildPlan> plans = new ArrayList<BuildPlan>();
            for (int y = region.y1; y <= region.y2; y += spacingY) {
                for (int x = region.x1; x <= region.x2; x += spacingX) {
                    Tile tile = Vars.world.tile(x, y);
                    if (tile == null) continue;
                    if (tile.block != null && tile.block != mindustry.content.Blocks.air) continue;
                    plans.add(new BuildPlan(x, y, blockId, 0));
                }
            }
            queue.plan(plans);
            msg("矩形填充已生成: " + plans.size() + " 个 " + blockId);
        } catch (Throwable t) {
            msg("生成失败: " + t.getMessage());
        }
    }

    /**
     * 圆形阵列：以选区中心为圆心，半径 radius，放置 count 个方块。
     */
    public void fillCircle(String blockId, int count, int radius) {
        if (!hasRegion()) {
            msg("未设定选区，先用 /ap sel");
            return;
        }
        Region region = getRegion();
        TileAnchor anchor = region.centerTile();
        if (anchor == null) {
            msg("选区中心越界");
            return;
        }
        try {
            Block block = planner.resolveBlock(blockId);
            if (block == null) {
                msg("未知方块: " + blockId);
                return;
            }
            List<BuildPlan> plans = new ArrayList<BuildPlan>();
            for (int i = 0; i < count; i++) {
                double angle = 2 * Math.PI * i / count;
                int x = anchor.tile.x + (int) Math.round(radius * Math.cos(angle));
                int y = anchor.tile.y + (int) Math.round(radius * Math.sin(angle));
                Tile tile = Vars.world.tile(x, y);
                if (tile == null) continue;
                if (tile.block != null && tile.block != mindustry.content.Blocks.air) continue;
                plans.add(new BuildPlan(x, y, blockId, 0));
            }
            queue.plan(plans);
            msg("圆形阵列已生成: " + plans.size() + " 个 " + blockId);
        } catch (Throwable t) {
            msg("生成失败: " + t.getMessage());
        }
    }

    // ==================== 分阶段建造 ====================

    /**
     * 以分阶段模式应用蓝图。
     */
    public void applyPhased(String name, int rotateTimes, boolean mirrorH, boolean mirrorV) {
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
        queue.planPhased(anchor.tile, bp);
        BuildPhases phases = queue.getBuildPhases();
        msg("分阶段建造已启动: " + bp.name() + "，共 " + phases.totalPhases() + " 个阶段");
        for (int i = 0; i < phases.totalPhases(); i++) {
            msg("  " + phases.phaseDescription(i));
        }
    }

    /**
     * 查看当前分阶段进度。
     */
    public void phaseStatus() {
        if (!queue.isPhaseMode() || queue.getBuildPhases() == null) {
            msg("当前非分阶段模式");
            return;
        }
        BuildPhases phases = queue.getBuildPhases();
        msg("阶段进度: " + (phases.currentPhase() + 1) + "/" + phases.totalPhases());
        msg("  当前: " + phases.phaseDescription(phases.currentPhase()));
        msg("  剩余: " + phases.remainingInCurrentPhase() + " 项 (总计 " + phases.totalRemaining() + ")");
    }

    // ==================== 资源检查模式 ====================

    /**
     * 切换资源检查模式（仅在材料充足时建造）。
     */
    public void toggleResourceCheck() {
        config.resourceCheckMode = !config.resourceCheckMode;
        config.save();
        msg("资源检查模式: " + (config.resourceCheckMode ? "开启" : "关闭"));
    }

    /**
     * 检查当前库存是否满足蓝图造价。
     */
    public void checkResources(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        List<ItemStack> cost = planner.totalCost(bp);
        if (cost.isEmpty()) {
            msg("蓝图无造价或为空");
            return;
        }
        msg("资源检查: " + name);
        boolean allOk = true;
        for (ItemStack need : cost) {
            Item item = need.item;
            int have = 0;
            try {
                have = Vars.player.team.core().items.get(item); // 版本敏感
            } catch (Throwable t) {
                have = -1;
            }
            boolean ok = have >= need.amount;
            allOk = allOk && ok;
            msg("  " + item.name + ": 需要 " + need.amount + " / 拥有 " + (have >= 0 ? have : "?") + (ok ? " ✓" : " ✗"));
        }
        msg(allOk ? "§a材料充足，可开始建造" : "§c材料不足，需补给");
    }

    // ==================== 配置管理 ====================

    /**
     * 显示当前配置。
     */
    public void showConfig() {
        msg("=== 当前配置 ===");
        msg("幽灵颜色: R=" + config.ghostR + " G=" + config.ghostG + " B=" + config.ghostB + " A=" + config.ghostA);
        msg("资源检查模式: " + (config.resourceCheckMode ? "开启" : "关闭"));
        msg("每目标最大建造单元: " + config.maxBuildersPerTile);
        msg("自动优化队列: " + (config.autoOptimizeQueue ? "开启" : "关闭"));
        msg("默认分阶段模式: " + (config.phaseModeDefault ? "开启" : "关闭"));
    }

    /**
     * 设置幽灵颜色。
     */
    public void setGhostColor(float r, float g, float b, float a) {
        config.ghostR = Math.max(0, Math.min(1, r));
        config.ghostG = Math.max(0, Math.min(1, g));
        config.ghostB = Math.max(0, Math.min(1, b));
        config.ghostA = Math.max(0, Math.min(1, a));
        config.save();
        msg("幽灵颜色已设置: R=" + config.ghostR + " G=" + config.ghostG + " B=" + config.ghostB + " A=" + config.ghostA);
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
