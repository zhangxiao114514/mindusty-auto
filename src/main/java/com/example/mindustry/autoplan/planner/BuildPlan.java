package com.example.mindustry.autoplan.planner;

/**
 * 单项建造计划：在 (x, y) 放置指定方块与旋转。
 * dispatched 标记用于避免向已派遣的单元重复下达建造指令。
 */
public class BuildPlan {
    public final int x;
    public final int y;
    public final String blockId;
    public final int rotation;
    public boolean dispatched = false; // 是否已派遣单元，避免重复下指令

    public BuildPlan(int x, int y, String blockId, int rotation) {
        this.x = x;
        this.y = y;
        this.blockId = blockId;
        this.rotation = rotation;
    }

    @Override
    public String toString() {
        return "BuildPlan[" + x + "," + y + "]=" + blockId + " rot=" + rotation;
    }
}
