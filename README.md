# Mindustry AutoPlanner — 自动建造规划器 (Java 开源 Mod)

Mindustry 的 Java Mod，在地图上设定选区、保存/加载建筑蓝图、幽灵预览、自动排队并派遣构造单元建造。

## 功能

| 指令 | 说明 |
|------|------|
| `/ap sel <x1> <y1> <x2> <y2>` | 设定矩形选区（瓦片坐标） |
| `/ap save <名称>` | 将选区内现有建筑保存为蓝图（持久化到磁盘） |
| `/ap load <名称>` | 从磁盘加载蓝图并注册 |
| `/ap list` | 列出已保存的蓝图 |
| `/ap apply <名称> [旋转] [h] [v]` | 把蓝图以选区中心为锚点排入自动建造队列，可选旋转(0-3次90°)与镜像(h=水平,v=垂直) |
| `/ap undo/redo` | 撤销/重做选区操作 |
| `/ap cost <名称>` | 预估蓝图总造价（物品及数量） |
| `/ap builders` | 查看当前可用的建造单元（同阵营且具备构造能力） |
| `/ap optimize` | 优化队列建造顺序（按依赖启发式：核心>发电>传送带>生产>防御>其他） |
| `/ap build` | 开始自动建造：优先直接放置，否则派遣最近的可建造单元前往建造 |
| `/ap queue` | 查看剩余队列数量 |
| `/ap cancel` | 取消建造队列 |
| `/ap toggle` | 开关幽灵预览 |
| `/ap clear` | 清空当前选区 |
| `/ap help` | 显示帮助 |

- 幽灵预览：计划建造的位置会以半透明绿色方块在地图上显示
- 蓝图持久化：保存到 `~/.mindustry/mods/autoplan/blueprints/<名称>.json`
- 建造完成后自动处理下一项（监听 `BuildEnd` 事件）
- 控制台输出中文日志，便于调试
- 蓝图支持旋转/镜像变换，自动调整方块旋转
- 智能建造顺序优化，减少依赖冲突
- 仅派遣具备构造能力的同阵营单元

## 项目结构

```
mindustry-autoplan/
├── build.gradle              # Gradle 构建（JDK 8+）
├── settings.gradle
├── gradle/wrapper/           # Gradle Wrapper 配置（需自行 `gradle wrapper` 生成 wrapper 脚本）
├── libs/.gitkeep             # 将 Mindustry 核心 jar（core-*.jar）放于此
├── src/main/resources/mod.json   # Mod 元数据
├── src/main/java/com/example/mindustry/autoplan/
│   ├── AutoPlannerMod.java   # Mod 入口：注册指令、事件监听
│   ├── input/PlanTool.java   # 选区与蓝图保存/加载/应用
│   ├── planner/
│   │   ├── Planner.java      # 蓝图注册表、方块解析、造价计算、待建标记
│   │   ├── Blueprint.java    # 蓝图数据结构（相对坐标条目）
│   │   ├── BuildPlan.java    # 单项建造计划
│   │   ├── BuildQueue.java   # 建造队列：直接放置 / 派遣单元
│   │   └── Region.java       # 矩形选区
│   ├── render/GhostRenderer.java # 幽灵预览渲染
│   └── io/LayoutIO.java      # 蓝图的轻量 JSON 读写
└── README.md
```

## 编译与安装

1. 安装 JDK 8+ 与 Gradle。
2. 从 Mindustry 的桌面版发布包中取出核心库（如 `core-12x.jar` / `game-core.jar`，文件名随版本而定）放入 `mindustry-autoplan/libs/`（Mod 版权归 Anuken，此处仅供本地编译，不随源码分发）。
3. `cd mindustry-autoplan && ./gradlew jar`（或先执行 `gradle wrapper` 生成 wrapper）。
4. 将 `build/libs/mindustry-autoplan-1.0.0.jar` 复制到 Mindustry 的 `mods/` 目录，启动游戏即可在控制台使用 `/ap ...` 指令。

## 使用流程示例

```
/ap sel 10 20 30 40        # 选定一个 21x21 的区域
/ap save my-base           # 保存为蓝图（持久化到磁盘）
/ap apply my-base 1 h      # 旋转90°并水平镜像后排入队列
/ap cost my-base           # 预估造价
/ap builders               # 查看可用建造单元
/ap optimize               # 优化建造顺序
/ap build                  # 开始自动建造
/ap queue                  # 查看剩余队列
/ap undo                   # 撤销上次选区操作
```

## 兼容性说明（必读）

本 Mod 按 Mindustry 12.x/13.x 时期的常见 Mod 编写习惯实现，以下 API 随 Mindustry 版本可能不同，如编译/运行失败请按你安装的版本调整：

- 事件注册：`Events.on(EventType.Draw.class, ...)` / `EventType.BuildEnd`；老版本可能需要 `Core.events.on(...)` 或 `Mod.registerEvent(...)`。
- 指令注册：`registerClientCommand` / `registerServerCommand`；部分版本只有 `registerCommand`。
- 放置建筑：`Vars.world.build(x, y, block, rotation, team)`；签名在不同版本可能不同。
- 单元建造命令：`unit.setCommand(new Command(Command.type.build, x, y))`；Command 的构造函数与枚举名随版本可能变化。
- 方块查找：`Blocks.get(id)`；你的版本可能是 `Blocks.valueOf` / `Items.get` / `Vars.content.block(...)`。
- 绘图：`Fill.square` / `Lines.square` / `Draw.z(Layer.block)`；若包路径不同请调整导入。

所有上述位置在代码中都已用中文注释标注。

## 许可证

MIT 开源。Mindustry 原版游戏及其资源版权归原作者所有，本 Mod 仅提供游戏内自动规划辅助功能。
