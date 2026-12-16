package com.example.mindustry.autoplan.planner;

import mindustry.type.Item;
import mindustry.type.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * 建造统计追踪：记录建造耗时、资源消耗、单元调度等。
 */
public class BuildStats {
    private long startTime = 0;
    private long endTime = 0;
    private int totalPlanned = 0;
    private int totalBuilt = 0;
    private int totalFailed = 0;
    private int directPlaced = 0;
    private int unitDispatched = 0;
    
    private final Map<String, Integer> blocksBuilt = new HashMap<String, Integer>();
    private final Map<Item, Long> resourcesConsumed = new HashMap<Item, Long>();
    private final Map<mindustry.entities.units.Unit, Integer> unitBuilds = new java.util.HashMap<mindustry.entities.units.Unit, Integer>();

    public void start() {
        startTime = System.currentTimeMillis();
        endTime = 0;
        totalPlanned = 0;
        totalBuilt = 0;
        totalFailed = 0;
        directPlaced = 0;
        unitDispatched = 0;
        blocksBuilt.clear();
        resourcesConsumed.clear();
        unitBuilds.clear();
    }

    public void recordPlanned(int count) {
        totalPlanned += count;
    }

    public void recordBuilt(BuildPlan plan, boolean direct) {
        totalBuilt++;
        if (direct) {
            directPlaced++;
        } else {
            unitDispatched++;
        }
        String blockId = plan.blockId;
        blocksBuilt.put(blockId, blocksBuilt.getOrDefault(blockId, 0) + 1);
    }

    public void recordFailed(BuildPlan plan) {
        totalFailed++;
    }

    public void recordUnitBuild(mindustry.entities.units.Unit unit) {
        if (unit != null) {
            unitBuilds.put(unit, unitBuilds.getOrDefault(unit, 0) + 1);
        }
    }

    public void recordResources(ItemStack[] costs) {
        if (costs == null) return;
        for (ItemStack stack : costs) {
            if (stack == null || stack.item == null) continue;
            resourcesConsumed.put(stack.item, 
                resourcesConsumed.getOrDefault(stack.item, 0L) + stack.amount);
        }
    }

    public void finish() {
        endTime = System.currentTimeMillis();
    }

    public long getDurationMs() {
        if (startTime == 0) return 0;
        long end = (endTime > 0) ? endTime : System.currentTimeMillis();
        return end - startTime;
    }

    public String getDurationString() {
        long ms = getDurationMs();
        long sec = ms / 1000;
        long min = sec / 60;
        long hr = min / 60;
        if (hr > 0) return String.format("%d时%d分%d秒", hr, min % 60, sec % 60);
        if (min > 0) return String.format("%d分%d秒", min, sec % 60);
        return String.format("%d秒", sec);
    }

    public int getTotalPlanned() {
        return totalPlanned;
    }

    public int getTotalBuilt() {
        return totalBuilt;
    }

    public int getTotalFailed() {
        return totalFailed;
    }

    public int getDirectPlaced() {
        return directPlaced;
    }

    public int getUnitDispatched() {
        return unitDispatched;
    }

    public Map<String, Integer> getBlocksBuilt() {
        return new HashMap<String, Integer>(blocksBuilt);
    }

    public Map<Item, Long> getResourcesConsumed() {
        return new HashMap<Item, Long>(resourcesConsumed);
    }

    public Map<mindustry.entities.units.Unit, Integer> getUnitBuilds() {
        return new java.util.HashMap<mindustry.entities.units.Unit, Integer>(unitBuilds);
    }

    public double getSuccessRate() {
        if (totalPlanned == 0) return 0;
        return (double) totalBuilt / totalPlanned * 100;
    }

    public void printSummary() {
        System.out.println("[AutoPlanner] ===== 建造统计 =====");
        System.out.println("  计划总数: " + totalPlanned);
        System.out.println("  成功建造: " + totalBuilt + " (" + String.format("%.1f%%", getSuccessRate()) + ")");
        System.out.println("  失败数量: " + totalFailed);
        System.out.println("  直接放置: " + directPlaced);
        System.out.println("  单元派遣: " + unitDispatched);
        System.out.println("  总耗时: " + getDurationString());
        
        if (!blocksBuilt.isEmpty()) {
            System.out.println("  方块统计:");
            for (Map.Entry<String, Integer> e : blocksBuilt.entrySet()) {
                System.out.println("    " + e.getKey() + ": " + e.getValue());
            }
        }
        if (!resourcesConsumed.isEmpty()) {
            System.out.println("  资源消耗:");
            for (Map.Entry<Item, Long> e : resourcesConsumed.entrySet()) {
                System.out.println("    " + e.getKey().name + ": " + e.getValue());
            }
        }
        if (!unitBuilds.isEmpty()) {
            System.out.println("  单元贡献:");
            for (Map.Entry<mindustry.entities.units.Unit, Integer> e : unitBuilds.entrySet()) {
                System.out.println("    " + e.getKey().type.name + ": " + e.getValue());
            }
        }
    }
}
