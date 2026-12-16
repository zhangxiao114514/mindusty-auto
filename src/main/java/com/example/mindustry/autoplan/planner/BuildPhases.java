package com.example.mindustry.autoplan.planner;

import mindustry.world.Tile;

import java.util.ArrayList;
import java.util.List;

/**
 * 分阶段建造计划：将蓝图按优先级分组，依次完成每个阶段。
 */
public class BuildPhases {
    private final List<List<BuildPlan>> phases;
    private int currentPhase = 0;

    public BuildPhases(List<List<BuildPlan>> phases) {
        this.phases = (phases == null) ? new ArrayList<List<BuildPlan>>() : new ArrayList<List<BuildPlan>>(phases);
    }

    public int totalPhases() {
        return phases.size();
    }

    public int currentPhase() {
        return currentPhase;
    }

    public List<BuildPlan> getCurrentPhasePlans() {
        if (currentPhase >= 0 && currentPhase < phases.size()) {
            return phases.get(currentPhase);
        }
        return new ArrayList<BuildPlan>();
    }

    public boolean hasNextPhase() {
        return currentPhase + 1 < phases.size();
    }

    public void nextPhase() {
        if (hasNextPhase()) {
            currentPhase++;
        }
    }

    public boolean isComplete() {
        return currentPhase >= phases.size();
    }

    public int remainingInCurrentPhase() {
        return getCurrentPhasePlans().size();
    }

    public int totalRemaining() {
        int sum = 0;
        for (int i = currentPhase; i < phases.size(); i++) {
            sum += phases.get(i).size();
        }
        return sum;
    }

    public List<BuildPlan> allRemaining() {
        List<BuildPlan> all = new ArrayList<BuildPlan>();
        for (int i = currentPhase; i < phases.size(); i++) {
            all.addAll(phases.get(i));
        }
        return all;
    }

    public String phaseDescription(int phaseIdx) {
        if (phaseIdx < 0 || phaseIdx >= phases.size()) {
            return "未知阶段";
        }
        List<BuildPlan> plans = phases.get(phaseIdx);
        if (plans.isEmpty()) {
            return "空阶段";
        }
        // 取第一个方块的类型作为阶段描述
        String blockId = plans.get(0).blockId;
        String desc = phaseNameForPriority(Planner.priorityStatic(blockId));
        return "阶段 " + (phaseIdx + 1) + "/" + phases.size() + ": " + desc + " (" + plans.size() + " 项)";
    }

    private String phaseNameForPriority(int priority) {
        if (priority <= 0) {
            return "核心/指挥中心";
        } else if (priority <= 10) {
            return "发电设施";
        } else if (priority <= 20) {
            return "资源采集";
        } else if (priority <= 30) {
            return "物流传送";
        } else if (priority <= 40) {
            return "存储设施";
        } else if (priority <= 50) {
            return "生产设施";
        } else if (priority <= 60) {
            return "防御设施";
        } else if (priority <= 70) {
            return "单位工厂";
        }
        return "其他设施";
    }
}
