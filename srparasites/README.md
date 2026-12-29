# SRParasites · Minecraft 1.20.1 Forge

将 Scape and Run: Parasites 1.9.21 从 Minecraft 1.12.2 移植到 **Minecraft Java 1.20.1、Forge 47.4.16、Java 17**。当前版本为 Alpha 2.3。原作归 Dhanantry 与 SRP 团队所有，仓库用于私下协作，未附带公开分发授权。

## 从这里开始

| 想做什么 | 入口 |
| --- | --- |
| 在游戏里试用 | [玩家说明](dist/使用说明.md) · [移植版 JAR](dist/SRParasites-1.20.1-1.9.21-port-alpha.jar) |
| 一起玩 OverLast 末世扩展 | [扩展说明和决战搭建](../overlast/dist/OverLast使用说明.md) · [独立扩展 JAR](../overlast/dist/OverLast-1.20.1-0.2.9B12-port-alpha.jar) · [扩展开发与复测](../overlast/README.md) |
| 了解当前功能和差异 | [项目交接](项目交接.md) · [两轮 Forge 回归](dist/Forge实测.txt) · [进化、专服与旧档验收](../第一阶段验收.md) |
| 选择开发任务 | [两包联合计划](../后续开发计划.md) · [本体计划](后续开发计划.md) · [125 项实体核对表](实体开发核对表.csv) |
| 阅读和修改实现 | [运行时代码](src/main/java/local/srp) · [集成测试](src/test/java/local/srp) · [转换和构建工具](buildtools) |

![适应长臂兽完整、断一侧和断两侧的对照](dist/触须实测.png)

## 本地开发

以下命令从仓库的 `srparasites/` 目录运行。[original/](original/) 保存 1.12.2 的参考输入和反编译代码。安装 1.20.1 版本请使用 [dist/](dist/) 下的 JAR。

1. 在 Windows 上准备 Python、JDK 17 和 PCL 的 Minecraft 1.20.1、Forge 47.4.16 游戏库。先在 [env.py](../shared/env.py) 核对 `mc`、`jdk` 和 `profile`。脚本中的路径来自初始开发机。
2. 缺少目标 PCL 实例时，先核对 [setup.py](../shared/setup.py) 的源版本和输出位置，再运行 `py ../shared/setup.py`。该步骤会在本机创建独立实例并准备编译依赖。
3. 运行 `py buildtools/build.py convert test check` 重新转换资源并检查编译。游戏内回归、打包和回退步骤见 [开发与复测](开发与复测.md)。

自动测试会修改 `build/client/saves/SRPValidation` 中的地形、实体和进化阶段。请保持测试目录与生存存档隔离。`py buildtools/publish.py --no-install` 只更新本体交付目录，省略 `--no-install` 会更新本机 PCL 中的同名模组。合装时先完成扩展构建和复测，再使用[双包安装工具](../shared/install_pair.py)。

## 提交改动

建议先在核对表中找到对应注册名，核实原始行为，再修改 `src/` 或 `buildtools/convert.py`。生成目录会在下次构建时被覆盖。初始快照已跟踪构建结果和测试世界，提交前用 `git status --short` 查看变动，按文件暂存本次任务涉及的代码、测试和记录，避免带入个人路径或无关日志。
