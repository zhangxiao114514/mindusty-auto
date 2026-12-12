package com.example.mindustry.autoplan.planner;

import mindustry.Vars;
import mindustry.world.Tile;

/**
 * 矩形选区，由两个对角瓦片坐标确定。
 */
public class Region {
    public final int x1;
    public final int y1;
    public final int x2;
    public final int y2;

    public Region(int x1, int y1, int x2, int y2) {
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
    }

    public int width() {
        return x2 - x1 + 1;
    }

    public int height() {
        return y2 - y1 + 1;
    }

    public boolean contains(int x, int y) {
        return x >= x1 && x <= x2 && y >= y1 && y <= y2;
    }

    /**
     * 选区中心瓦片，作为蓝图套用时的默认锚点。
     * 若中心越界则返回 null。
     */
    public Tile centerTile() {
        int cx = (x1 + x2) / 2;
        int cy = (y1 + y2) / 2;
        try {
            return Vars.world.tile(cx, cy);
        } catch (Throwable t) {
            return null;
        }
    }

    @Override
    public String toString() {
        return "Region[" + x1 + "," + y1 + "-" + x2 + "," + y2 + "]";
    }
}
