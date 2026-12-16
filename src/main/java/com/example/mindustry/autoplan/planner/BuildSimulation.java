package com.example.mindustry.autoplan.planner;

import mindustry.type.Item;
import mindustry.type.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 建造模拟预览：预估建造时间、资源消耗曲线、并行度分析。
 */
public class BuildSimulation {
    private final List<BuildPlan> plans;
    private final int builderCount;
    private final double builderSpeed; // 格/秒
    private final Map<Item, Long> availableResources;

    public BuildSimulation(List<BuildPlan> plans, int builderCount, double builderSpeed) {
        this.plans = (plans == null) ? new ArrayList<BuildPlan>() : new ArrayList<BuildPlan>(plans);
        this.builderCount = Math.max(1, builderCount);
        this.builderSpeed = Math.max(0.1, builderSpeed);
        this.availableResources = new HashMap<Item, Long>();
    }

    public void setAvailableResources(Map<Item, Long> resources) {
        this.availableResources.clear();
        if (resources != null) {
            this.availableResources.putAll(resources);
        }
    }

    /**
     * 运行模拟，返回结果。
     */
    public SimulationResult simulate(Planner planner) {
        SimulationResult result = new SimulationResult();
        result.totalPlans = plans.size();
        
        if (plans.isEmpty()) {
            result.estimatedTimeMs = 0;
            return result;
        }

        // 计算总造价
        Map<Item, Long> totalCost = new HashMap<Item, Long>();
        for (BuildPlan p : plans) {
            mindustry.type.Block block = planner.resolveBlock(p.blockId);
            if (block != null && block.buildCost != null) {
                for (ItemStack stack : block.buildCost) {
                    if (stack != null && stack.item != null) {
                        totalCost.put(stack.item, 
                            totalCost.getOrDefault(stack.item, 0L) + stack.amount);
                    }
                }
            }
        }
        result.totalCost = totalCost;

        // 检查资源是否充足
        result.resourcesSufficient = true;
        for (Map.Entry<Item, Long> entry : totalCost.entrySet()) {
            Long have = availableResources.get(entry.getKey());
            if (have == null || have < entry.getValue()) {
                result.resourcesSufficient = false;
                break;
            }
        }

        // 简化模拟：假设所有建造并行，受限于建造单元数
        // 实际中需要考虑移动时间、建造时间、依赖关系
        int parallelism = Math.min(builderCount, plans.size());
        
        // 估算单个建筑平均建造时间（移动+建造）
        // 假设平均移动距离 20 格，建造时间 1 秒
        double avgMoveTime = 20.0 / builderSpeed; // 秒
        double avgBuildTime = 1.0; // 秒
        double avgTimePerBuild = avgMoveTime + avgBuildTime;
        
        // 总时间 = (总数量 / 并行度) * 单次平均时间
        double estimatedSeconds = (plans.size() / (double) parallelism) * avgTimePerBuild;
        result.estimatedTimeMs = (long) (estimatedSeconds * 1000);
        result.parallelism = parallelism;
        result.avgTimePerBuild = avgTimePerBuild;

        // 资源消耗曲线（简化：线性增长）
        result.resourceTimeline = generateResourceTimeline(totalCost, plans.size(), parallelism);
        
        // 瓶颈分析
        result.bottlenecks = analyzeBottlenecks(plans, planner);

        return result;
    }

    private List<ResourceSnapshot> generateResourceTimeline(Map<Item, Long> totalCost, 
                                                            int totalBuilds, int parallelism) {
        List<ResourceSnapshot> timeline = new ArrayList<ResourceSnapshot>();
        int steps = Math.max(1, totalBuilds / parallelism);
        for (int i = 0; i <= steps; i++) {
            double progress = (double) i / steps;
            Map<Item, Long> consumed = new HashMap<Item, Long>();
            for (Map.Entry<Item, Long> e : totalCost.entrySet()) {
                consumed.put(e.getKey(), (long) (e.getValue() * progress));
            }
            timeline.add(new ResourceSnapshot(progress, consumed));
        }
        return timeline;
    }

    private List<String> analyzeBottlenecks(List<BuildPlan> plans, Planner planner) {
        List<String> bottlenecks = new ArrayList<String>();
        
        // 统计各类型数量
        Map<String, Integer> typeCount = new HashMap<String, Integer>();
        for (BuildPlan p : plans) {
            String blockId = p.blockId;
            typeCount.put(blockId, typeCount.getOrDefault(blockId, 0) + 1);
        }
        
        // 找出数量最多的类型
        String mostCommon = null;
        int maxCount = 0;
        for (Map.Entry<String, Integer> e : typeCount.entrySet()) {
            if (e.getValue() > maxCount) {
                maxCount = e.getValue();
                mostCommon = e.getKey();
            }
        }
        if (mostCommon != null) {
            bottlenecks.add("主要方块: " + mostCommon + " x" + maxCount);
        }
        
        // 检查高优先级建筑（核心、发电）是否在队列前端
        boolean hasCoreEarly = false;
        for (int i = 0; i < Math.min(5, plans.size()); i++) {
            int pri = Planner.priorityStatic(plans.get(i).blockId);
            if (pri <= 10) {
                hasCoreEarly = true;
                break;
            }
        }
        if (!hasCoreEarly && plans.size() > 5) {
            bottlenecks.add("建议将核心/发电设施放在队列前端");
        }
        
        // 建造单元是否充足
        if (parallelism < plans.size() / 10) {
            bottlenecks.add("建造单元可能不足，建议增加建造单元或使用直接放置模式");
        }
        
        return bottlenecks;
    }

    public static class SimulationResult {
        public int totalPlans = 0;
        public long estimatedTimeMs = 0;
        public int parallelism = 1;
        public double avgTimePerBuild = 0;
        public Map<Item, Long> totalCost = new HashMap<Item, Long>();
        public boolean resourcesSufficient = true;
        public List<ResourceSnapshot> resourceTimeline = new ArrayList<ResourceSnapshot>();
        public List<String> bottlenecks = new ArrayList<String>();

        public String getTimeString() {
            long ms = estimatedTimeMs;
            long sec = ms / 1000;
            long min = sec / 60;
            if (min > 0) return String.format("%d分%d秒", min, sec % 60);
            return String.format("%d秒", sec);
        }
    }

    public static class ResourceSnapshot {
        public final double progress; // 0.0 - 1.0
        public final Map<Item, Long> consumed;

        public ResourceSnapshot(double progress, Map<Item, Long> consumed) {
            this.progress = progress;
            this.consumed = consumed;
        }
    }
}
