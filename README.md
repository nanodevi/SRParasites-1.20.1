# 寄生兽本体与 OverLast 扩展

适用于 Minecraft Java 1.20.1、Forge 47.4.16、Java 17。**只玩本体时装第一个 JAR，玩 OverLast 时将两个 JAR 放进同一实例的 `mods`。** 两个工程的 `original/` 都保存着 1.12.2 原包，请勿装入 1.20.1。

| 工程 | 1.20.1 成品 | 玩家说明 | 开发与复测 |
| --- | --- | --- | --- |
| [SRParasites 本体](srparasites/) | [Alpha 2.2](srparasites/dist/SRParasites-1.20.1-1.9.21-port-alpha.jar) | [使用说明](srparasites/dist/使用说明.md) | [本体工程](srparasites/README.md) |
| [OverLast 末世扩展](overlast/) | [Alpha 1](overlast/dist/OverLast-1.20.1-0.2.9B12-port-alpha.jar) | [生存与决战](overlast/dist/OverLast使用说明.md) | [扩展工程](overlast/README.md) |

## 文件放在哪里

两个工程使用相同的目录结构。原包和反编译参考在 `original/`，Java 源码、资源和测试在 `src/`，各自的构建与发布脚本在 `buildtools/`。从 `dist/` 取成品、说明和实测记录。

`build/` 中保留了各自的生成文件、日志和测试世界。清理构建目录前请先备份需要保留的存档和历史版本。旧日志中的路径记录的是当时的目录结构。

[shared/](shared/) 存放共用的 [本机环境配置](shared/env.py)、[Forge 环境准备脚本](shared/setup.py)、[测试客户端启动脚本](shared/launch.py) 和 [工具与映射](shared/tools/)。

## 从仓库根目录检查编译

```powershell
py srparasites/buildtools/build.py convert test check
py overlast/buildtools/build.py test check
```

两条命令分别更新各自的编译输出，不会安装到 PCL。扩展构建读取 `srparasites/dist/` 中的本体 JAR。更换本体版本时，请一起核对扩展依赖和兼容性。

本仓库仅供私下协作。原作与资源的权利归各自作者所有。
