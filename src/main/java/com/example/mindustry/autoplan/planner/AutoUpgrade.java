package com.example.mindustry.autoplan.planner;

import com.example.mindustry.autoplan.io.LayoutIO;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.type.Block;
import mindustry.world.Tile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 自动升级/维修模式：
 * - 扫描选区内的建筑
 * - 检测可升级的建筑（如铜墙->钛墙、小炮塔->大炮塔）
 * - 检测损坏建筑（血量 < 阈值）并生成维修计划
 * - 生成建造队列执行升级/维修
 */
public class AutoUpgrade {
    private final Planner planner;

    // 升级映射：低级 -> 高级
    private static final Map<String, String> UPGRADE_MAP = new HashMap<String, String>();
    static {
        // 墙
        UPGRADE_MAP.put("copper-wall", "titanium-wall");
        UPGRADE_MAP.put("titanium-wall", "plastanium-wall");
        UPGRADE_MAP.put("plastanium-wall", "phase-wall");
        UPGRADE_MAP.put("large-copper-wall", "large-titanium-wall");
        UPGRADE_MAP.put("large-titanium-wall", "large-plastanium-wall");
        // 炮塔
        UPGRADE_MAP.put("duo", "scatter");
        UPGRADE_MAP.put("scatter", "hail");
        UPGRADE_MAP.put("hail", "wave");
        UPGRADE_MAP.put("wave", "tsunami");
        UPGRADE_MAP.put("lancer", "parallax");
        UPGRADE_MAP.put("parallax", "spectre");
        UPGRADE_MAP.put("meltdown", "salvo");
        UPGRADE_MAP.put("salvo", "tsunami");
        // 传送带
        UPGRADE_MAP.put("conveyor", "titanium-conveyor");
        UPGRADE_MAP.put("titanium-conveyor", "plastanium-conveyor");
        UPGRADE_MAP.put("router", "titanium-router");
        UPGRADE_MAP.put("titanium-router", "plastanium-router");
        // 存储
        UPGRADE_MAP.put("vault", "large-vault");
        UPGRADE_MAP.put("container", "vault");
        // 发电
        UPGRADE_MAP.put("combustion-generator", "thermal-generator");
        UPGRADE_MAP.put("thermal-generator", "differential-generator");
        UPGRADE_MAP.put("rtg-generator", "differential-generator");
        // 钻机
        UPGRADE_MAP.put("mechanical-drill", "pneumatic-drill");
        UPGRADE_MAP.put("pneumatic-drill", "laser-drill");
        // 工厂
        UPGRADE_MAP.put("copper-smelter", "copper-factory");
        UPGRADE_MAP.put("lead-smelter", "lead-factory");
        UPGRADE_MAP.put("graphite-press", "graphite-factory");
        UPGRADE_MAP.put("silicon-smelter", "silicon-factory");
        UPGRADE_MAP.put("titanium-smelter", "titanium-factory");
        UPGRADE_MAP.put("surge-smelter", "surge-factory");
        UPGRADE_MAP.put("phase-smelter", "phase-factory");
    }

    // 维修血量阈值（低于此比例触发维修）
    private double repairThreshold = 0.5; // 50%

    public AutoUpgrade(Planner planner) {
        this.planner = planner;
    }

    public void setRepairThreshold(double threshold) {
        this.repairThreshold = Math.max(0, Math.min(1, threshold));
    }

    /**
     * 扫描选区，生成升级/维修蓝图。
     * 返回包含升级和维修条目的新蓝图。
     */
    public UpgradeResult scanRegion(int x1, int y1, int x2, int y2) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minY = Math.min(y1, y2);
        int maxY = Math.max(y1, y2);

        List<UpgradeEntry> upgrades = new ArrayList<UpgradeEntry>();
        List<RepairEntry> repairs = new ArrayList<RepairEntry>();

        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                Tile tile = Vars.world.tile(x, y);
                if (tile == null) continue;
                
                Block block = tile.block;
                if (block == null || block == mindustry.content.Blocks.air) continue;
                
                // 检查升级
                String blockName = block.name;
                if (UPGRADE_MAP.containsKey(blockName)) {
                    String upgraded = UPGRADE_MAP.get(blockName);
                    // 验证升级目标存在
                    try {
                        Block targetBlock = planner.resolveBlock(upgraded);
                        if (targetBlock != null) {
                            upgrades.add(new UpgradeEntry(x, y, blockName, upgraded, 
                                tile.build != null ? tile.build.rotation : 0));
                        }
                    } catch (Throwable ignored) {}
                }
                
                // 检查维修
                if (tile.build != null) {
                    float healthRatio = tile.build.health / tile.build.maxHealth;
                    if (healthRatio < repairThreshold) {
                        repairs.add(new RepairEntry(x, y, blockName, 
                            tile.build != null ? tile.build.rotation : 0,
                            tile.build.health, tile.build.maxHealth));
                    }
                }
            }
        }

        return new UpgradeResult(upgrades, repairs);
    }

    /**
     * 将扫描结果转换为建造计划。
     */
    public List<BuildPlan> toBuildPlans(UpgradeResult result) {
        List<BuildPlan> plans = new ArrayList<BuildPlan>();
        
        // 先处理维修（直接放置相同方块即可触发维修逻辑）
        for (RepairEntry r : result.repairs) {
            plans.add(new BuildPlan(r.x, r.y, r.blockId, r.rotation));
        }
        
        // 再处理升级（需要先拆除再建造，或直接放置高级方块）
        // 这里生成高级方块的建造计划，实际执行时会覆盖原位置
        for (UpgradeEntry u : result.upgrades) {
            plans.add(new BuildPlan(u.x, u.y, u.upgradedId, u.rotation));
        }
        
        return plans;
    }

    /**
     * 获取可用的升级路径（用于显示帮助）。
     */
    public Map<String, String> getUpgradeMap() {
        return new HashMap<String, String>(UPGRADE_MAP);
    }

    public static class UpgradeResult {
        public final List<UpgradeEntry> upgrades;
        public final List<RepairEntry> repairs;

        public UpgradeResult(List<UpgradeEntry> upgrades, List<RepairEntry> repairs) {
            this.upgrades = upgrades;
            this.repairs = repairs;
        }

        public int total() {
            return upgrades.size() + repairs.size();
        }
    }

    public static class UpgradeEntry {
        public final int x, y;
        public final String currentId;
        public final String upgradedId;
        public final int rotation;

        public UpgradeEntry(int x, int y, String currentId, String upgradedId, int rotation) {
            this.x = x;
            this.y = y;
            this.currentId = currentId;
            this.upgradedId = upgradedId;
            this.rotation = rotation;
        }
    }

    public static class RepairEntry {
        public final int x, y;
        public final String blockId;
        public final int rotation;
        public final float currentHealth;
        public final float maxHealth;

        public RepairEntry(int x, int y, String blockId, int rotation, 
                          float currentHealth, float maxHealth) {
            this.x = x;
            this.y = y;
            this.blockId = blockId;
            this.rotation = rotation;
            this.currentHealth = currentHealth;
            this.maxHealth = maxHealth;
        }

        public float getHealthRatio() {
            return maxHealth > 0 ? currentHealth / maxHealth : 0;
        }
    }
}
