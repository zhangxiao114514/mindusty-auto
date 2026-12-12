package com.example.mindustry.autoplan.planner;

import com.example.mindustry.autoplan.render.GhostRenderer;

import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.entities.units.Unit;
import mindustry.gen.Command;
import mindustry.world.Tile;

import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/**
 * 自动建造队列：持有待建造项，每帧尝试直接放置或派遣最近的同阵营单元建造。
 *
 * 版本敏感 API：
 * - Vars.world.units 遍历方式
 * - unit.setCommand(new Command(Command.type.build, x, y))
 * - Vars.world.build(x, y, block, rotation, team)
 * - Vars.tilesize
 * - unit.team / Vars.player.team
 * - Vars.player（可能为 null，服务器/专服环境下）
 *
 * 所有版本敏感处均已用 try/catch 包裹并用中文注释标注，升级 Mindustry 版本时
 * 只需把对应的 API 调用替换为新签名即可。
 */
public class BuildQueue {
    private final Planner planner;
    private final Deque<BuildPlan> queue = new LinkedList<BuildPlan>();
    private final Set<String> placed = new HashSet<String>(); // 已入队的坐标 "x,y"
    private volatile boolean running = false;

    public BuildQueue(Planner planner) {
        this.planner = planner;
    }

    /**
     * 把一张蓝图以 anchor 为锚点（通常是选区中心瓦片）排入队列。
     * 会跳过已占用/越界/已入队的位置。
     */
    public synchronized void plan(Tile anchor, Blueprint blueprint) {
        if (anchor == null || blueprint == null) {
            return;
        }
        for (Blueprint.Entry e : blueprint.entries()) {
            int x = anchor.x + e.dx;
            int y = anchor.y + e.dy;
            String k = x + "," + y;
            if (placed.contains(k)) {
                continue;
            }
            Tile tile = Vars.world.tile(x, y);
            if (tile == null) {
                continue;
            }
            Block current = tile.block;
            if (current != null && current != mindustry.content.Blocks.air) {
                continue; // 被占用，跳过（可在此处改为拆除后再建）
            }
            queue.addLast(new BuildPlan(x, y, e.blockId, e.rotation));
            placed.add(k);
            planner.markPending(x, y);
        }
    }

    /**
     * 直接追加若干建造计划（用于导入蓝图等场景）。
     */
    public synchronized void plan(List<BuildPlan> plans) {
        if (plans == null) {
            return;
        }
        for (BuildPlan p : plans) {
            String k = p.x + "," + p.y;
            if (placed.contains(k)) {
                continue;
            }
            queue.addLast(p);
            placed.add(k);
            planner.markPending(p.x, p.y);
        }
    }

    public synchronized void start() {
        running = true;
    }

    public synchronized void cancel() {
        running = false;
        queue.clear();
        placed.clear();
        planner.clearAllPending();
    }

    public synchronized int size() {
        return queue.size();
    }

    public synchronized boolean isRunning() {
        return running;
    }

    public synchronized BuildPlan peek() {
        return queue.peek();
    }

    /**
     * 取出当前快照，供幽灵预览渲染使用。
     */
    public synchronized List<BuildPlan> snapshot() {
        return new ArrayList<BuildPlan>(queue);
    }

    /**
     * 每帧由 Mod.update() 调用。
     * 逻辑：优先直接放置（单机/创造服/调试模式下可用），否则派遣最近的可建造单元。
     */
    public void update() {
        if (!running) {
            return;
        }

        while (!queue.isEmpty()) {
            BuildPlan next = queue.peek();
            Tile tile = Vars.world.tile(next.x, next.y);

            if (tile == null) {
                poll(next);
                continue;
            }

            // 目标位置已有建筑：若已是期望方块，则视为完成
            Block current = tile.block;
            if (current != null && current != mindustry.content.Blocks.air) {
                Block target = planner.resolveBlock(next.blockId);
                if (current == target
                        || (current.name != null && target != null && current.name.equals(target.name))) {
                    poll(next);
                    continue;
                }
            }

            // 已派遣单元正在前往，本帧不再重复下指令
            if (next.dispatched) {
                return;
            }

            // 优先尝试直接放置（单机/创造服/调试模式下可用）
            if (tryDirectPlace(tile, next)) {
                poll(next);
                continue;
            }

            // 否则寻找最近的同阵营可建造单元派遣建造
            Unit unit = nearestConstructor(tile);
            if (unit != null) {
                next.dispatched = true;
                try {
                    float wx = tile.x * Vars.tilesize;
                    float wy = tile.y * Vars.tilesize;
                    unit.setCommand(new Command(Command.type.build, wx, wy)); // 版本敏感：Command 签名可能不同
                } catch (Throwable t) {
                    // 派遣失败，重置 dispatched 以便下一帧重试
                    next.dispatched = false;
                    System.err.println("[AutoPlanner] 派遣单元失败: " + t.getMessage());
                }
                return; // 等待单元到达，BuildEnd 会触发 poll
            }

            // 暂无可用单元，下一帧再试
            return;
        }
    }

    /**
     * 建造完成回调（由 EventType.BuildEnd 触发）。
     */
    public void onBuildComplete(Tile tile) {
        if (tile == null) {
            return;
        }
        String k = tile.x + "," + tile.y;
        placed.remove(k);
        planner.clearPending(tile.x, tile.y);
        synchronized (this) {
            Iterator<BuildPlan> it = queue.iterator();
            while (it.hasNext()) {
                BuildPlan p = it.next();
                if (p.x == tile.x && p.y == tile.y) {
                    it.remove();
                    break;
                }
            }
        }
    }

    private synchronized void poll(BuildPlan p) {
        if (queue.removeFirstOccurrence(p)) {
            placed.remove(p.x + "," + p.y);
            p.dispatched = false;
            planner.clearPending(p.x, p.y);
        }
    }

    private boolean tryDirectPlace(Tile tile, BuildPlan plan) {
        Block block = planner.resolveBlock(plan.blockId);
        if (block == null) {
            return false;
        }
        try {
            // 版本敏感：World.build 的签名因版本而异（可能是 build(int,int,Block,int,Team)）
            Vars.world.build(tile.x, tile.y, block, plan.rotation, tile.team);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private Unit nearestConstructor(Tile tile) {
        Unit nearest = null;
        float best = Float.MAX_VALUE;
        float wx = tile.x * Vars.tilesize;
        float wy = tile.y * Vars.tilesize;
        try {
            for (Unit unit : Vars.world.units) { // 版本敏感：Units 遍历方式可能不同
                if (unit == null || unit.team == null) {
                    continue;
                }
                // 只派遣玩家阵营的单元；若 Vars.player 为 null（服务器环境），则跳过单元派遣
                if (Vars.player == null || unit.team != Vars.player.team) {
                    continue;
                }
                // 可在此处追加过滤：仅派遣可建造的单元类型（unit.type.construct 等）
                float d = unit.dst(wx, wy);
                if (d < best) {
                    best = d;
                    nearest = unit;
                }
            }
        } catch (Throwable t) {
            System.err.println("[AutoPlanner] 遍历单元失败: " + t.getMessage());
        }
        return nearest;
    }
}
