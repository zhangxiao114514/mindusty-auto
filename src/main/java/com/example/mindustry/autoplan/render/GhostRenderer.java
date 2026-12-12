package com.example.mindustry.autoplan.render;

import com.example.mindustry.autoplan.planner.BuildPlan;
import com.example.mindustry.autoplan.planner.BuildQueue;
import com.example.mindustry.autoplan.planner.Planner;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.graphics.Draw;
import mindustry.graphics.Fill;
import mindustry.graphics.Layer;
import mindustry.graphics.Lines;
import mindustry.type.Block;
import mindustry.world.Tile;

import java.util.List;

/**
 * 幽灵预览渲染器：把建造队列中的计划以半透明方块画在地图上。
 *
 * 版本敏感 API（随 Mindustry 版本可能不同，见 README“兼容性说明”）：
 * - Draw.color / Draw.z / Fill.square / Lines.square / Layer.block
 * - tile.worldx() / tile.worldy() / Vars.tilesize
 * - Vars.world.tile(x, y)
 *
 * 所有版本敏感处均已用中文注释标注，升级 Mindustry 版本时按实际签名调整导入即可。
 */
public class GhostRenderer {
    private final BuildQueue queue;
    private final Planner planner;

    // 半透明绿色：R,G,B,A
    private static final float GHOST_R = 0.0f;
    private static final float GHOST_G = 1.0f;
    private static final float GHOST_B = 0.0f;
    private static final float GHOST_A = 0.35f;

    public GhostRenderer(BuildQueue queue, Planner planner) {
        this.queue = queue;
        this.planner = planner;
    }

    public void draw() {
        List<BuildPlan> snapshot = queue.snapshot();
        if (snapshot.isEmpty()) {
            return;
        }

        try {
            Draw.z(Layer.block);
            for (BuildPlan p : snapshot) {
                Tile tile = Vars.world.tile(p.x, p.y);
                if (tile == null) {
                    continue;
                }

                Block block = planner.resolveBlock(p.blockId);
                if (block == null) {
                    continue;
                }
                float size = block.size * Vars.tilesize;
                float cx = tile.worldx() + Vars.tilesize / 2f;
                float cy = tile.worldy() + Vars.tilesize / 2f;

                Draw.color(GHOST_R, GHOST_G, GHOST_B, GHOST_A);
                Fill.square(cx, cy, size);
                Draw.color(); // 重置为白色
                Lines.square(cx, cy, size);
            }
        } catch (Throwable t) {
            // 绘图失败不应中断游戏，只在控制台记录
            System.err.println("[AutoPlanner] 幽灵预览绘制失败: " + t.getMessage());
        }
    }
}
