package com.example.mindustry.autoplan.input;

import com.example.mindustry.autoplan.io.BlueprintShare;
import com.example.mindustry.autoplan.io.ConfigIO;
import com.example.mindustry.autoplan.io.LayoutIO;
import com.example.mindustry.autoplan.io.LogicExport;
import com.example.mindustry.autoplan.io.SchematicIO;
import com.example.mindustry.autoplan.planner.AutoUpgrade;
import com.example.mindustry.autoplan.planner.Blueprint;
import com.example.mindustry.autoplan.planner.BuildPhases;
import com.example.mindustry.autoplan.planner.BuildPlan;
import com.example.mindustry.autoplan.planner.BuildQueue;
import com.example.mindustry.autoplan.planner.BuildSimulation;
import com.example.mindustry.autoplan.planner.BuildStats;
import com.example.mindustry.autoplan.planner.Planner;
import com.example.mindustry.autoplan.planner.Region;
import com.example.mindustry.autoplan.planner.TemplateLibrary;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.type.Block;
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
 * 图案填充、分阶段建造、资源检查模式、配置管理、
 * 蓝图分享、自动升级/维修、建造模拟、模板库、建造统计、逻辑导出。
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

    // 自动升级/维修
    private AutoUpgrade autoUpgrade;

    // 建造统计
    private BuildStats buildStats;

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
        this.autoUpgrade = new AutoUpgrade(planner);
        this.buildStats = new BuildStats();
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

    public AutoUpgrade getAutoUpgrade() {
        return autoUpgrade;
    }

    public BuildStats getBuildStats() {
        return buildStats;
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

    // ==================== 蓝图分享 ====================

    /**
     * 生成蓝图分享码。
     */
    public void shareBlueprint(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        String code = BlueprintShare.encode(bp);
        if (code == null) {
            msg("生成分享码失败");
            return;
        }
        msg("分享码: " + code);
        msg("使用 /ap importshare <代码> 导入");
    }

    /**
     * 从分享码导入蓝图。
     */
    public void importShare(String shareCode) {
        Blueprint bp = BlueprintShare.decode(shareCode);
        if (bp == null) {
            msg("导入失败：无效的分享码");
            return;
        }
        planner.register(bp);
        msg("已从分享码导入蓝图: " + bp.name() + " (" + bp.size() + " 个方块)");
    }

    // ==================== 自动升级/维修 ====================

    /**
     * 扫描选区生成升级/维修计划。
     */
    public void scanUpgrade() {
        if (!hasRegion()) {
            msg("未设定选区，先用 /ap sel");
            return;
        }
        Region region = getRegion();
        AutoUpgrade.UpgradeResult result = autoUpgrade.scanRegion(region.x1, region.y1, region.x2, region.y2);
        
        if (result.total() == 0) {
            msg("选区内无可升级/维修建筑");
            return;
        }
        
        msg("扫描结果: 升级 " + result.upgrades.size() + " 处，维修 " + result.repairs.size() + " 处");
        
        for (AutoUpgrade.UpgradeEntry u : result.upgrades) {
            msg("  升级: (" + u.x + "," + u.y + ") " + u.currentId + " -> " + u.upgradedId);
        }
        for (AutoUpgrade.RepairEntry r : result.repairs) {
            msg("  维修: (" + r.x + "," + r.y + ") " + r.blockId + " (" + (int)(r.getHealthRatio()*100) + "%)");
        }
        
        // 生成建造计划但不自动入队，让用户确认
        List<BuildPlan> plans = autoUpgrade.toBuildPlans(result);
        msg("可用 /ap applyupgrade 执行以上计划");
        // 临时存储
        this.pendingUpgradePlans = plans;
    }

    /**
     * 执行待处理的升级/维修计划。
     */
    public void applyUpgrade() {
        if (pendingUpgradePlans == null || pendingUpgradePlans.isEmpty()) {
            msg("无待执行升级计划，先用 /ap scanupgrade");
            return;
        }
        queue.plan(pendingUpgradePlans);
        msg("升级/维修计划已排入队列: " + pendingUpgradePlans.size() + " 项");
        pendingUpgradePlans = null;
    }

    /**
     * 设置维修血量阈值。
     */
    public void setRepairThreshold(float threshold) {
        autoUpgrade.setRepairThreshold(threshold);
        msg("维修阈值已设置: " + (int)(threshold * 100) + "%");
    }

    // ==================== 建造模拟 ====================

    /**
     * 模拟建造过程并显示预估。
     */
    public void simulateBuild(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        Region region = getRegion();
        if (region == null) {
            msg("未设定选区，无法模拟");
            return;
        }
        TileAnchor anchor = region.centerTile();
        if (anchor == null) {
            msg("选区中心越界");
            return;
        }
        
        // 收集计划
        List<BuildPlan> plans = new ArrayList<BuildPlan>();
        for (Blueprint.Entry e : bp.entries()) {
            int x = anchor.tile.x + e.dx;
            int y = anchor.tile.y + e.dy;
            plans.add(new BuildPlan(x, y, e.blockId, e.rotation));
        }
        
        // 获取可用建造单元数
        List<mindustry.entities.units.Unit> builders = planner.findConstructors(anchor.tile);
        int builderCount = builders.size();
        
        // 获取当前资源
        Map<Item, Long> resources = new HashMap<Item, Long>();
        try {
            mindustry.type.ItemStack[] items = Vars.player.team.core().items.all();
            for (mindustry.type.ItemStack stack : items) {
                if (stack != null && stack.item != null) {
                    resources.put(stack.item, (long) stack.amount);
                }
            }
        } catch (Throwable ignored) {}
        
        BuildSimulation sim = new BuildSimulation(plans, builderCount, 5.0); // 假设 5 格/秒
        sim.setAvailableResources(resources);
        BuildSimulation.SimulationResult result = sim.simulate(planner);
        
        msg("=== 建造模拟: " + name + " ===");
        msg("总方块数: " + result.totalPlans);
        msg("可用建造单元: " + builderCount);
        msg("并行度: " + result.parallelism);
        msg("预估耗时: " + result.getTimeString());
        msg("资源充足: " + (result.resourcesSufficient ? "§a是" : "§c否"));
        
        if (!result.bottlenecks.isEmpty()) {
            msg("瓶颈分析:");
            for (String b : result.bottlenecks) {
                msg("  - " + b);
            }
        }
    }

    // ==================== 模板库 ====================

    /**
     * 列出所有可用模板。
     */
    public void listTemplates() {
        String[] names = TemplateLibrary.getNames();
        if (names.length == 0) {
            msg("暂无预设模板");
            return;
        }
        msg("预设模板列表:");
        for (String n : names) {
            TemplateLibrary.Template t = TemplateLibrary.get(n);
            msg("  " + t.id + ": " + t.name + " - " + t.description);
        }
        msg("使用 /ap template <名称> 生成");
    }

    /**
     * 生成模板到选区中心。
     */
    public void generateTemplate(String name) {
        TemplateLibrary.Template t = TemplateLibrary.get(name);
        if (t == null) {
            msg("未知模板: " + name + "，用 /ap templates 查看列表");
            return;
        }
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
        
        List<Blueprint.Entry> entries = t.generator.generate(anchor.tile.x, anchor.tile.y);
        List<BuildPlan> plans = new ArrayList<BuildPlan>();
        for (Blueprint.Entry e : entries) {
            int x = anchor.tile.x + e.dx;
            int y = anchor.tile.y + e.dy;
            Tile tile = Vars.world.tile(x, y);
            if (tile == null) continue;
            if (tile.block != null && tile.block != mindustry.content.Blocks.air) continue;
            plans.add(new BuildPlan(x, y, e.blockId, e.rotation));
        }
        
        queue.plan(plans);
        msg("模板 " + t.name + " 已生成: " + plans.size() + " 个方块");
    }

    // ==================== 建造统计 ====================

    /**
     * 开始统计新建造任务。
     */
    public void startStats() {
        buildStats.start();
        buildStats.recordPlanned(queue.size());
        msg("建造统计已开始");
    }

    /**
     * 显示建造统计摘要。
     */
    public void showStats() {
        buildStats.printSummary();
    }

    /**
     * 重置统计。
     */
    public void resetStats() {
        buildStats = new BuildStats();
        msg("统计已重置");
    }

    // ==================== 逻辑导出 ====================

    /**
     * 导出蓝图为逻辑处理器代码。
     */
    public void exportLogic(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        String code = LogicExport.exportBuildLogic(bp, "@unit");
        if (code.isEmpty()) {
            msg("导出失败：蓝图为空");
            return;
        }
        msg("=== 逻辑代码 (复制到逻辑处理器) ===");
        msg(code);
        msg("=== 结束 ===");
    }

    /**
     * 导出蓝图完整逻辑程序。
     */
    public void exportLogicFull(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        String code = LogicExport.exportFullProgram(bp, "@unit");
        if (code.isEmpty()) {
            msg("导出失败：蓝图为空");
            return;
        }
        msg("=== 完整逻辑程序 ===");
        msg(code);
        msg("=== 结束 ===");
    }

    /**
     * 导出蓝图可读文本。
     */
    public void exportReadable(String name) {
        Blueprint bp = planner.resolveBlueprint(name);
        String text = LogicExport.exportReadable(bp);
        msg(text);
    }

    // 临时存储待执行的升级计划
    private List<BuildPlan> pendingUpgradePlans = null;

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
