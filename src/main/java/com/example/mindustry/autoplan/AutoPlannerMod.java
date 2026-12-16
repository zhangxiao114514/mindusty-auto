package com.example.mindustry.autoplan;

import com.example.mindustry.autoplan.input.PlanTool;
import com.example.mindustry.autoplan.io.LayoutIO;
import com.example.mindustry.autoplan.planner.Blueprint;
import com.example.mindustry.autoplan.planner.BuildQueue;
import com.example.mindustry.autoplan.planner.Planner;
import com.example.mindustry.autoplan.render.GhostRenderer;
import mindustry.Vars;
import mindustry.game.EventType;
import mindustry.mod.Mod;

/**
 * Mindustry AutoPlanner —— 自动建造规划器 Mod 入口。
 *
 * 注册控制台指令 /ap ...、监听 Draw / BuildEnd 事件、驱动建造队列。
 *
 * 版本敏感 API（随 Mindustry 版本可能不同，见 README“兼容性说明”）：
 * - Events.on / registerClientCommand / registerServerCommand
 * - EventType.Draw / EventType.BuildEnd（ev.tile）
 * - Vars.world.build(x, y, block, rotation, team)
 * - Vars.world.units、unit.setCommand(new Command(Command.type.build, x, y))
 * - Blocks.get(id)
 * - Vars.player.sendMessage / 向客户端显示消息的 API
 *
 * 所有版本敏感处均已用中文注释标注，升级 Mindustry 版本时按实际签名调整即可。
 */
public class AutoPlannerMod extends Mod {
    public static final String MOD_ID = "autoplan";
    public static final String VERSION = "1.1.0";

    private final Planner planner = new Planner();
    private final BuildQueue buildQueue = new BuildQueue(planner);
    private final PlanTool planTool = new PlanTool(planner, buildQueue);
    private final GhostRenderer ghostRenderer = new GhostRenderer(buildQueue, planner);
    private boolean enabled = true;

    @Override
    public void init() {
        System.out.println("[AutoPlanner] Mod 初始化中... 版本 " + VERSION);

        // 读取已保存的蓝图
        for (Blueprint bp : LayoutIO.listSaved()) {
            Blueprint loaded = LayoutIO.load(bp);
            if (loaded != null) {
                planner.register(loaded);
            }
        }
        System.out.println("[AutoPlanner] 已注册 " + planner.blueprintCount() + " 张蓝图");

        // 每帧绘制幽灵预览
        Events.on(EventType.Draw.class, ev -> {
            if (enabled) {
                ghostRenderer.draw();
            }
        });

        // 建造完成：从队列移除并自动处理下一项
        Events.on(EventType.BuildEnd.class, ev -> {
            if (enabled && ev.tile != null) {
                buildQueue.onBuildComplete(ev.tile);
            }
        });

        // 客户端指令（游戏控制台输入 /ap ...）
        registerClientCommand("ap", args -> runCommand(args));
        // 服务端同名指令（若服务器也安装本 Mod）
        registerServerCommand("ap", args -> runCommand(args));

        System.out.println("[AutoPlanner] 指令 /ap 已注册，输入 /ap help 查看帮助");
    }

    @Override
    public void update() {
        // 驱动建造队列：派遣单元、检查完成
        buildQueue.update();
    }

    private void runCommand(String[] args) {
        if (args == null || args.length == 0) {
            printUsage();
            return;
        }

        switch (args[0].toLowerCase()) {
            case "help":
                printUsage();
                break;
            case "toggle":
                enabled = !enabled;
                msg(enabled ? "§a自动规划已开启" : "§c自动规划已关闭");
                break;
            case "sel":
                if (args.length != 5) {
                    msg("用法: /ap sel <x1> <y1> <x2> <y2>");
                    return;
                }
                try {
                    planTool.select(
                            Integer.parseInt(args[1]),
                            Integer.parseInt(args[2]),
                            Integer.parseInt(args[3]),
                            Integer.parseInt(args[4]));
                    msg("§a选区已设定: (" + args[1] + "," + args[2] + ") - (" + args[3] + "," + args[4] + ")");
                } catch (NumberFormatException e) {
                    msg("§c坐标必须为整数");
                }
                break;
            case "save":
                if (args.length < 2) {
                    msg("用法: /ap save <名称>");
                    return;
                }
                planTool.saveBlueprint(args[1]);
                break;
            case "load":
                if (args.length < 2) {
                    msg("用法: /ap load <名称>");
                    return;
                }
                planTool.loadBlueprintIntoRegion(args[1]);
                break;
            case "list":
                planTool.listBlueprints();
                break;
            case "clear":
                planTool.clear();
                break;
            case "undo":
                planTool.undo();
                break;
            case "redo":
                planTool.redo();
                break;
            case "apply":
                if (args.length < 2) {
                    msg("用法: /ap apply <蓝图名称> [旋转次数] [h] [v]");
                    msg("  旋转次数: 0-3 (90°/次)，h=水平镜像，v=垂直镜像");
                    return;
                }
                int rotate = 0;
                boolean h = false, v = false;
                if (args.length >= 3) {
                    try {
                        rotate = Integer.parseInt(args[2]);
                    } catch (NumberFormatException e) {
                        // 可能是 h/v 标记
                        for (int i = 2; i < args.length; i++) {
                            if ("h".equalsIgnoreCase(args[i])) {
                                h = true;
                            } else if ("v".equalsIgnoreCase(args[i])) {
                                v = true;
                            } else {
                                try {
                                    rotate = Integer.parseInt(args[i]);
                                } catch (NumberFormatException ignored) {
                                }
                            }
                        }
                    }
                }
                if (args.length >= 4) {
                    for (int i = 3; i < args.length; i++) {
                        if ("h".equalsIgnoreCase(args[i])) {
                            h = true;
                        } else if ("v".equalsIgnoreCase(args[i])) {
                            v = true;
                        }
                    }
                }
                planTool.apply(args[1], rotate, h, v);
                break;
            case "cost":
            case "estimate":
                if (args.length < 2) {
                    msg("用法: /ap cost <蓝图名称>");
                    return;
                }
                planTool.estimateCost(args[1]);
                break;
            case "builders":
                planTool.listBuilders();
                break;
            case "optimize":
                planTool.optimizeQueue();
                break;
            case "build":
                buildQueue.start();
                msg("§a已开始自动建造，队列中 " + buildQueue.size() + " 项");
                break;
            case "queue":
            case "listq":
                msg("§e建造队列剩余: " + buildQueue.size());
                break;
            case "cancel":
                buildQueue.cancel();
                msg("§c已取消建造队列");
                break;
            default:
                msg("§c未知子指令，输入 /ap help 查看帮助");
        }
    }

    private void printUsage() {
        msg("§b=== AutoPlanner " + VERSION + " ===");
        msg("/ap sel <x1> <y1> <x2> <y2>  - 设置选区");
        msg("/ap save <名>   - 将选区内容保存为蓝图");
        msg("/ap load <名>   - 加载蓝图");
        msg("/ap apply <名> [旋转] [h] [v] - 排入队列(旋转0-3次,h水平镜像,v垂直镜像)");
        msg("/ap undo/redo   - 撤销/重做选区");
        msg("/ap cost <名>   - 预估蓝图造价");
        msg("/ap builders    - 查看可用建造单元");
        msg("/ap optimize    - 优化队列建造顺序");
        msg("/ap build       - 开始自动建造");
        msg("/ap queue       - 查看剩余队列");
        msg("/ap cancel      - 取消建造队列");
        msg("/ap toggle      - 开关幽灵预览");
        msg("/ap list        - 列出已保存蓝图");
        msg("/ap clear       - 清空选区");
    }

    private void msg(String text) {
        // 版本敏感：向客户端显示消息的 API 可能不同（如 Vars.player.sendMessage / 网络聊天包）。
        // 这里先输出到控制台，供调试时查看。
        System.out.println("[AutoPlanner] " + text);
    }
}
