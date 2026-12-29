# 寄生兽本体与 OverLast 扩展

适用于 Minecraft Java 1.20.1、Forge 47.4.16、Java 17。**只玩本体时装第一个 JAR，玩 OverLast 时将两个 JAR 放进同一实例的 `mods`。** 两个工程的 `original/` 都保存着 1.12.2 原包，请勿装入 1.20.1。

| 工程 | 1.20.1 成品 | 玩家说明 | 开发与复测 |
| --- | --- | --- | --- |
| [SRParasites 本体](srparasites/) | [Alpha 2.3](srparasites/dist/SRParasites-1.20.1-1.9.21-port-alpha.jar) | [使用说明](srparasites/dist/使用说明.md) | [本体工程](srparasites/README.md) |
| [OverLast 末世扩展](overlast/) | [Alpha 1.1](overlast/dist/OverLast-1.20.1-0.2.9B12-port-alpha.jar) | [生存与决战](overlast/dist/OverLast使用说明.md) | [扩展工程](overlast/README.md) |

两个 JAR 沿用原文件名。**本体 Alpha 2.3 与扩展 Alpha 1.1 必须配对更新**，客户端和专服使用同一组文件。先备份完整世界。升级现有 1.20.1 存档时，旧的休眠正点数会保留，详见[旧档核对方法](srparasites/dist/使用说明.md#旧档进化点)。

## 适配进度

第一阶段的进化点、自然生成解锁与两包接口已接入，见[第一阶段验收记录](第一阶段验收.md)。下一批处理本源碎块、样本制作、净化边界和决战结算。

从 [两包联合开发计划](后续开发计划.md) 查看优先级和验收顺序。按功能排查时，可直接打开 [本体缺口与测试用例](srparasites/后续开发计划.md)、[125 项实体核对表](srparasites/实体开发核对表.csv) 或 [OverLast 缺口与测试用例](overlast/后续开发计划.md)。

## 文件放在哪里

两个工程使用相同的目录结构。原包和反编译参考在 `original/`，Java 源码、资源和测试在 `src/`，各自的构建与发布脚本在 `buildtools/`。从 `dist/` 取成品、说明和实测记录。

`build/` 中保留了各自的生成文件、日志和测试世界。清理构建目录前请先备份需要保留的存档和历史版本。旧日志中的路径记录的是当时的目录结构。

[shared/](shared/) 存放共用的 [本机环境配置](shared/env.py)、[Forge 环境准备脚本](shared/setup.py)、[测试客户端启动脚本](shared/launch.py) 和 [工具与映射](shared/tools/)。

## 从仓库根目录检查编译

```powershell
py srparasites/buildtools/build.py convert test check
py overlast/buildtools/build.py test check
```

两条命令分别更新各自的编译输出，不会安装到 PCL。扩展和双包安装工具使用 Python 3.11+ 的 `tomllib`。扩展构建读取 `srparasites/dist/` 中的本体 JAR。更换本体版本时，请一起核对扩展依赖和兼容性。

两边都完成发布验证后，在根目录执行 `py shared/install_pair.py` 可以只检查版本与实测哈希。关闭目标游戏实例，再运行 `py shared/install_pair.py install` 可成对更新本机 PCL，旧文件备份在 `.work/previous-pairs/`。只玩本体时直接取本体 `dist/` 下的 JAR。

本仓库仅供私下协作。原作与资源的权利归各自作者所有。
