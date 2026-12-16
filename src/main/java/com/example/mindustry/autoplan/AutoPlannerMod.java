package com.example.mindustry.autoplan;

import com.example.mindustry.autoplan.input.PlanTool;
import com.example.mindustry.autoplan.io.BlueprintShare;
import com.example.mindustry.autoplan.io.ConfigIO;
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
    public static final String VERSION = "1.3.0";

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

        // 应用配置到幽灵渲染器
        planTool.getConfig().applyToGhostRenderer(ghostRenderer);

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
                parseApplyArgs(args, false);
                break;
            case "applyphased":
            case "applyphase":
                if (args.length < 2) {
                    msg("用法: /ap applyphased <蓝图名称> [旋转次数] [h] [v]");
                    msg("  分阶段建造：按优先级分组依次完成");
                    return;
                }
                parseApplyArgs(args, true);
                break;
            case "phase":
                planTool.phaseStatus();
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
                planTool.startStats();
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
            // ===== Schematic =====
            case "export":
                if (args.length < 2) {
                    msg("用法: /ap export <蓝图名称>");
                    return;
                }
                planTool.exportSchematic(args[1]);
                break;
            case "import":
                if (args.length < 2) {
                    msg("用法: /ap import <文件名>");
                    return;
                }
                planTool.importSchematic(args[1]);
                break;
            case "schematics":
            case "schematiclist":
                planTool.listSchematics();
                break;
            // ===== 图案填充 =====
            case "fill":
                if (args.length < 2) {
                    msg("用法: /ap fill line|rect|circle <参数...>");
                    msg("  line <方块> <数量> <dx> <dy> <间距>");
                    msg("  rect <方块> <间距X> <间距Y>");
                    msg("  circle <方块> <数量> <半径>");
                    return;
                }
                handleFill(args);
                break;
            // ===== 资源检查 =====
            case "resources":
            case "rescheck":
                if (args.length < 2) {
                    msg("用法: /ap resources <蓝图名称>");
                    return;
                }
                planTool.checkResources(args[1]);
                break;
            case "reschecktoggle":
                planTool.toggleResourceCheck();
                break;
            // ===== 配置 =====
            case "config":
                planTool.showConfig();
                break;
            case "ghostcolor":
                if (args.length < 5) {
                    msg("用法: /ap ghostcolor <r> <g> <b> <a> (0.0-1.0)");
                    return;
                }
                try {
                    float r = Float.parseFloat(args[1]);
                    float g = Float.parseFloat(args[2]);
                    float b = Float.parseFloat(args[3]);
                    float a = Float.parseFloat(args[4]);
                    planTool.setGhostColor(r, g, b, a);
                } catch (NumberFormatException e) {
                    msg("§c颜色值必须为 0.0-1.0 的数字");
                }
                break;
            // ===== v1.3.0 新增 =====
            // 蓝图分享
            case "share":
                if (args.length < 2) {
                    msg("用法: /ap share <蓝图名称>");
                    return;
                }
                planTool.shareBlueprint(args[1]);
                break;
            case "importshare":
                if (args.length < 2) {
                    msg("用法: /ap importshare <分享码>");
                    return;
                }
                // 合并剩余参数作为分享码（可能包含特殊字符）
                StringBuilder shareCode = new StringBuilder();
                for (int i = 1; i < args.length; i++) {
                    if (i > 1) shareCode.append(" ");
                    shareCode.append(args[i]);
                }
                planTool.importShare(shareCode.toString());
                break;
            // 自动升级/维修
            case "scanupgrade":
                planTool.scanUpgrade();
                break;
            case "applyupgrade":
                planTool.applyUpgrade();
                break;
            case "repairthreshold":
                if (args.length < 2) {
                    msg("用法: /ap repairthreshold <0.0-1.0> (如 0.5 表示 50%)");
                    return;
                }
                try {
                    float threshold = Float.parseFloat(args[1]);
                    planTool.setRepairThreshold(threshold);
                } catch (NumberFormatException e) {
                    msg("§c阈值必须为 0.0-1.0 的数字");
                }
                break;
            // 建造模拟
            case "simulate":
            case "sim":
                if (args.length < 2) {
                    msg("用法: /ap simulate <蓝图名称>");
                    return;
                }
                planTool.simulateBuild(args[1]);
                break;
            // 模板库
            case "templates":
            case "templatelist":
                planTool.listTemplates();
                break;
            case "template":
                if (args.length < 2) {
                    msg("用法: /ap template <模板名称>");
                    msg("用 /ap templates 查看可用模板");
                    return;
                }
                planTool.generateTemplate(args[1]);
                break;
            // 建造统计
            case "stats":
                planTool.showStats();
                break;
            case "statsreset":
                planTool.resetStats();
                break;
            // 逻辑导出
            case "exportlogic":
                if (args.length < 2) {
                    msg("用法: /ap exportlogic <蓝图名称>");
                    return;
                }
                planTool.exportLogic(args[1]);
                break;
            case "exportlogicfull":
                if (args.length < 2) {
                    msg("用法: /ap exportlogicfull <蓝图名称>");
                    return;
                }
                planTool.exportLogicFull(args[1]);
                break;
            case "exportreadable":
                if (args.length < 2) {
                    msg("用法: /ap exportreadable <蓝图名称>");
                    return;
                }
                planTool.exportReadable(args[1]);
                break;
            default:
                msg("§c未知子指令，输入 /ap help 查看帮助");
        }
    }

    private void parseApplyArgs(String[] args, boolean phased) {
        int rotate = 0;
        boolean h = false, v = false;
        if (args.length >= 3) {
            try {
                rotate = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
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
        if (phased) {
            planTool.applyPhased(args[1], rotate, h, v);
        } else {
            planTool.apply(args[1], rotate, h, v);
        }
    }

    private void handleFill(String[] args) {
        String type = args[1].toLowerCase();
        try {
            if ("line".equals(type)) {
                if (args.length < 7) {
                    msg("用法: /ap fill line <方块> <数量> <dx> <dy> <间距>");
                    return;
                }
                String block = args[2];
                int count = Integer.parseInt(args[3]);
                int dx = Integer.parseInt(args[4]);
                int dy = Integer.parseInt(args[5]);
                int spacing = Integer.parseInt(args[6]);
                planTool.fillLine(block, count, dx, dy, spacing);
            } else if ("rect".equals(type)) {
                if (args.length < 5) {
                    msg("用法: /ap fill rect <方块> <间距X> <间距Y>");
                    return;
                }
                String block = args[2];
                int sx = Integer.parseInt(args[3]);
                int sy = Integer.parseInt(args[4]);
                planTool.fillRect(block, sx, sy);
            } else if ("circle".equals(type)) {
                if (args.length < 5) {
                    msg("用法: /ap fill circle <方块> <数量> <半径>");
                    return;
                }
                String block = args[2];
                int count = Integer.parseInt(args[3]);
                int radius = Integer.parseInt(args[4]);
                planTool.fillCircle(block, count, radius);
            } else {
                msg("§c未知填充类型: " + type + " (支持: line, rect, circle)");
            }
        } catch (NumberFormatException e) {
            msg("§c数字参数格式错误");
        }
    }

    private void printUsage() {
        msg("§b=== AutoPlanner " + VERSION + " ===");
        msg("/ap sel <x1> <y1> <x2> <y2>  - 设置选区");
        msg("/ap save <名>   - 将选区内容保存为蓝图");
        msg("/ap load <名>   - 加载蓝图");
        msg("/ap apply <名> [旋转] [h] [v] - 排入队列(旋转0-3次,h水平镜像,v垂直镜像)");
        msg("/ap applyphased <名> [旋转] [h] [v] - 分阶段建造");
        msg("/ap undo/redo   - 撤销/重做选区");
        msg("/ap cost <名>   - 预估蓝图造价");
        msg("/ap builders    - 查看可用建造单元");
        msg("/ap optimize    - 优化队列建造顺序");
        msg("/ap phase       - 查看分阶段进度");
        msg("/ap build       - 开始自动建造");
        msg("/ap queue       - 查看剩余队列");
        msg("/ap cancel      - 取消建造队列");
        msg("/ap toggle      - 开关幽灵预览");
        msg("/ap list        - 列出已保存蓝图");
        msg("/ap clear       - 清空选区");
        msg("");
        msg("§e=== Schematic 导入导出 ===");
        msg("/ap export <名>       - 导出为 .msch 格式");
        msg("/ap import <文件名>   - 从 .msch 导入");
        msg("/ap schematics        - 列出 Schematic 文件");
        msg("");
        msg("§e=== 图案填充 ===");
        msg("/ap fill line <方块> <数量> <dx> <dy> <间距> - 线性阵列");
        msg("/ap fill rect <方块> <间距X> <间距Y>     - 矩形网格填充");
        msg("/ap fill circle <方块> <数量> <半径>     - 圆形阵列");
        msg("");
        msg("§e=== 资源检查 ===");
        msg("/ap resources <名>    - 检查材料是否充足");
        msg("/ap reschecktoggle    - 切换资源检查模式");
        msg("");
        msg("§e=== 配置 ===");
        msg("/ap config           - 显示当前配置");
        msg("/ap ghostcolor <r> <g> <b> <a> - 设置幽灵颜色 (0.0-1.0)");
        msg("");
        msg("§e=== v1.3.0 新增 ===");
        msg("§d--- 蓝图分享 ---");
        msg("/ap share <名>        - 生成分享码(Base64)");
        msg("/ap importshare <码>  - 从分享码导入");
        msg("§d--- 自动升级/维修 ---");
        msg("/ap scanupgrade       - 扫描选区可升级/维修建筑");
        msg("/ap applyupgrade      - 执行升级/维修计划");
        msg("/ap repairthreshold <值> - 设置维修血量阈值(0.0-1.0)");
        msg("§d--- 建造模拟 ---");
        msg("/ap simulate <名>     - 预估建造时间/资源/瓶颈");
        msg("§d--- 模板库 ---");
        msg("/ap templates         - 列出预设模板");
        msg("/ap template <名>     - 生成模板到选区中心");
        msg("§d--- 建造统计 ---");
        msg("/ap stats             - 显示建造统计摘要");
        msg("/ap statsreset        - 重置统计");
        msg("§d--- 逻辑导出 ---");
        msg("/ap exportlogic <名>      - 导出建造逻辑代码");
        msg("/ap exportlogicfull <名>  - 导出完整逻辑程序");
        msg("/ap exportreadable <名>   - 导出可读文本");
    }

    private void msg(String text) {
        // 版本敏感：向客户端显示消息的 API 可能不同（如 Vars.player.sendMessage / 网络聊天包）。
        // 这里先输出到控制台，供调试时查看。
        System.out.println("[AutoPlanner] " + text);
    }
}
