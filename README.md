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
| `/ap applyphased <名称> [旋转] [h] [v]` | **分阶段建造**：按优先级分组依次完成（核心→发电→物流→生产→防御...） |
| `/ap phase` | 查看分阶段建造进度 |
| `/ap undo/redo` | 撤销/重做选区操作（最多20步历史） |
| `/ap cost <名称>` | 预估蓝图总造价（物品及数量） |
| `/ap builders` | 查看当前可用的建造单元（同阵营且具备构造能力） |
| `/ap optimize` | 优化队列建造顺序（按依赖启发式） |
| `/ap build` | 开始自动建造：优先直接放置，否则派遣最近的可建造单元前往建造 |
| `/ap queue` | 查看剩余队列数量 |
| `/ap cancel` | 取消建造队列 |
| `/ap toggle` | 开关幽灵预览 |
| `/ap clear` | 清空当前选区 |
| `/ap help` | 显示帮助 |

**Schematic 导入导出（兼容原版格式）**
| 指令 | 说明 |
|------|------|
| `/ap export <名称>` | 导出蓝图为 `.msch` 格式（可被游戏内 Schematic 工具读取） |
| `/ap import <文件名>` | 从 `.msch` 文件导入蓝图 |
| `/ap schematics` | 列出所有 Schematic 文件 |

**图案填充工具**
| 指令 | 说明 |
|------|------|
| `/ap fill line <方块> <数量> <dx> <dy> <间距>` | 线性阵列：从中心沿方向重复放置 |
| `/ap fill rect <方块> <间距X> <间距Y>` | 矩形网格填充：在选区内按间距铺设 |
| `/ap fill circle <方块> <数量> <半径>` | 圆形阵列：以中心为圆心均匀分布 |

**资源检查模式**
| 指令 | 说明 |
|------|------|
| `/ap resources <名称>` | 检查核心库存是否满足蓝图造价 |
| `/ap reschecktoggle` | 切换资源检查模式（开启后仅在材料充足时建造） |

**配置管理**
| 指令 | 说明 |
|------|------|
| `/ap config` | 显示当前配置 |
| `/ap ghostcolor <r> <g> <b> <a>` | 设置幽灵预览颜色 (0.0-1.0) |

**v1.3.0 新增功能**

**蓝图分享（跨存档/多人传递）**
| 指令 | 说明 |
|------|------|
| `/ap share <名称>` | 生成 Base64 压缩分享码（聊天可发送） |
| `/ap importshare <分享码>` | 从分享码导入蓝图 |

**自动升级/维修**
| 指令 | 说明 |
|------|------|
| `/ap scanupgrade` | 扫描选区：检测可升级建筑(铜墙→钛墙等)、损坏建筑 |
| `/ap applyupgrade` | 执行升级/维修计划 |
| `/ap repairthreshold <0.0-1.0>` | 设置维修触发血量阈值（默认 0.5 = 50%） |

**建造模拟预览**
| 指令 | 说明 |
|------|------|
| `/ap simulate <名称>` | 预估建造时间、资源消耗曲线、并行度、瓶颈分析 |

**模板库（预设常见布局）**
| 指令 | 说明 |
|------|------|
| `/ap templates` | 列出预设模板 |
| `/ap template <名称>` | 生成模板到选区中心 |
| 内置模板 | core-defense(核心防御圈)、resource-line(资源线)、power-array(发电阵列)、basic-factory(基础生产线)、turret-wall(炮塔墙)、unit-factories(工厂群)、phase-array(相位阵列) |

**建造统计追踪**
| 指令 | 说明 |
|------|------|
| `/ap stats` | 显示建造统计：成功率、耗时、方块分布、资源消耗、单元贡献 |
| `/ap statsreset` | 重置统计 |

**逻辑处理器导出**
| 指令 | 说明 |
|------|------|
| `/ap exportlogic <名称>` | 导出建造指令序列（用于逻辑处理器） |
| `/ap exportlogicfull <名称>` | 导出完整逻辑程序（含循环、变量、条件） |
| `/ap exportreadable <名称>` | 导出可读文本文档 |

- 幽灵预览：计划建造的位置会以半透明方块在地图上显示（颜色可配置）
- 蓝图持久化：保存到 `~/.mindustry/mods/autoplan/blueprints/<名称>.json`
- Schematic 文件：`~/.mindustry/mods/autoplan/schematics/<名称>.msch`
- 配置文件：`~/.mindustry/mods/autoplan/config.json`
- 建造完成后自动处理下一项（监听 `BuildEnd` 事件）
- 控制台输出中文日志，便于调试
- 蓝图支持旋转/镜像变换，自动调整方块旋转
- 智能建造顺序优化，减少依赖冲突
- 仅派遣具备构造能力的同阵营单元
- 分阶段建造：按功能优先级自动分组，逐阶段完成
- 蓝图分享：Base64+GZIP 压缩，适配聊天长度限制
- 自动升级：内置 30+ 升级路径（墙、炮塔、传送带、发电、钻机、工厂等）
- 维修模式：血量低于阈值自动加入维修队列
- 模拟预估：并行度分析、资源时间线、瓶颈提示
- 逻辑导出：生成可直接在逻辑处理器运行的代码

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
│   ├── input/PlanTool.java   # 选区与蓝图保存/加载/应用、填充工具、资源检查、分享、升级、模拟、模板、统计、逻辑导出
│   ├── planner/
│   │   ├── Planner.java      # 蓝图注册表、方块解析、造价计算、待建标记、分阶段拆分
│   │   ├── Blueprint.java    # 蓝图数据结构（相对坐标条目）
│   │   ├── BuildPlan.java    # 单项建造计划
│   │   ├── BuildQueue.java   # 建造队列：直接放置 / 派遣单元、分阶段支持
│   │   ├── BuildPhases.java  # 分阶段建造状态管理
│   │   ├── BuildSimulation.java # 建造模拟预览
│   │   ├── BuildStats.java   # 建造统计追踪
│   │   ├── AutoUpgrade.java  # 自动升级/维修扫描
│   │   ├── TemplateLibrary.java # 模板库
│   │   └── Region.java       # 矩形选区
│   ├── render/GhostRenderer.java # 幽灵预览渲染
│   └── io/
│       ├── LayoutIO.java     # 蓝图的轻量 JSON 读写
│       ├── SchematicIO.java  # 原版 .msch 格式导入导出
│       ├── ConfigIO.java     # 配置文件管理
│       ├── BlueprintShare.java # 蓝图分享编码 (Base64+GZIP)
│       └── LogicExport.java  # 逻辑处理器代码导出
└── README.md
```

## 编译与安装

1. 安装 JDK 8+ 与 Gradle。
2. 从 Mindustry 的桌面版发布包中取出核心库（如 `core-12x.jar` / `game-core.jar`，文件名随版本而定）放入 `mindustry-autoplan/libs/`（Mod 版权归 Anuken，此处仅供本地编译，不随源码分发）。
3. `cd mindustry-autoplan && ./gradlew jar`（或先执行 `gradle wrapper` 生成 wrapper）。
4. 将 `build/libs/mindustry-autoplan-1.3.0.jar` 复制到 Mindustry 的 `mods/` 目录，启动游戏即可在控制台使用 `/ap ...` 指令。

## 使用流程示例

```
/ap sel 10 20 30 40        # 选定一个 21x21 的区域
/ap save my-base           # 保存为蓝图（持久化到磁盘）
/ap export my-base         # 导出为 .msch 格式（可在游戏内 Schematic 工具使用）
/ap apply my-base 1 h      # 旋转90°并水平镜像后排入队列
/ap applyphased my-base    # 分阶段建造：核心→发电→传送带→生产→防御...
/ap cost my-base           # 预估造价
/ap resources my-base      # 检查核心库存材料是否充足
/ap reschecktoggle         # 开启资源检查模式（仅材料充足时建造）
/ap builders               # 查看可用建造单元
/ap optimize               # 优化建造顺序
/ap fill rect copper-wall 2 2  # 选区内每隔2格放铜墙
/ap fill circle turret 8 5       # 以中心为圆心放8个炮塔
/ap share my-base          # 生成分享码发给队友
/ap importshare APBP1:...  # 队友导入分享码
/ap scanupgrade            # 扫描选区可升级/维修建筑
/ap applyupgrade           # 执行升级/维修
/ap simulate my-base       # 预估建造时间/资源
/ap templates              # 查看预设模板
/ap template core-defense  # 生成核心防御圈模板
/ap build                  # 开始自动建造
/ap queue                  # 查看剩余队列
/ap phase                  # 查看分阶段进度
/ap stats                  # 查看建造统计
/ap exportlogic my-base    # 导出逻辑代码
/ap config                 # 查看配置
/ap ghostcolor 1 0 0 0.5   # 设置幽灵颜色为半透明红色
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
