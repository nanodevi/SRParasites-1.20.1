# OverLast 本地适配工程

[玩家说明](dist/OverLast使用说明.md) · [测试摘要](dist/OverLast实测.txt) · [正式包](dist/OverLast-1.20.1-0.2.9B12-port-alpha.jar)

本工程通过 [shared](../shared/) 复用 Forge 47.4.16、JDK 17、PCL 路径与命名映射。输入为 `original/OverLast-1.12.2-0.2.9B12.jar` 和 [本体成品目录](../srparasites/dist/) 中的 SRP Alpha 2.2。本体与扩展独立构建，保留两者的原作者署名。仅供本机及私有协作使用。

| 入口 | 作用 |
| --- | --- |
| [构建](buildtools/build.py) · [转换](buildtools/overlast_assets.py) | 读取旧包纹理、配方、翻译和本体阶段表、家族表，生成资源并编译重映射。旧版类不随包发布 |
| [Srp.java](src/main/java/local/overlast/Srp.java) | 对 Alpha 2.2 的包内可见成员集中做反射访问，直接读写本体 Progress 和 Nodes。新版本本体需复核成员、依赖版本和数据表 |
| [Survival.java](src/main/java/local/overlast/Survival.java) · [Sync.java](src/main/java/local/overlast/Sync.java) · [Client.java](src/main/java/local/overlast/Client.java) | 玩家数据在 Forge 持久 NBT 的 OverLast 下，每 10 tick 同步到客户端。客户端处理快捷键和 HUD |
| [CalendarData.java](src/main/java/local/overlast/CalendarData.java) · [Battle.java](src/main/java/local/overlast/Battle.java) | 主世界 data/overlast_calendar.dat 存季节和决战。预备、四波、胜利与失败分别使用 0、1～4、5、6，决战完成后 state 为 4 |
| [Device.java](src/main/java/local/overlast/Device.java) · [Specimens.java](src/main/java/local/overlast/Specimens.java) | 分维度保存净化队列，样本按主背包材料一次性结算。原包感染样本配置中 biomeheart 的数量为 0，未额外收费 |
| [测试](src/test/java/local/overlast/Validation.java) · [交付检查](buildtools/publish.py) | 独立客户端测试数据位于 `build/client`，正式包不含测试代码 |

## 从扩展目录复测

先进入仓库的 `overlast/` 目录。`py buildtools/build.py test check` 只做转换和编译。以下命令先新建测试世界，再用相同的测试包从磁盘加载一次。测试会清理测试区、变更游戏规则并改写进化数据。测试世界必须和用户存档分开。

```powershell
$ErrorActionPreference = 'Stop'
$world = Join-Path (Get-Location) 'build/client/saves/OverLastValidation'
if (Test-Path -LiteralPath $world) {
    Rename-Item -LiteralPath $world -NewName ('Previous-OL-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
}
py buildtools/build.py test launch
if ($LASTEXITCODE -ne 0) { throw "首轮验证失败" }
Copy-Item -LiteralPath build/game.log -Destination build/fresh.log
py ../shared/launch.py overlast
if ($LASTEXITCODE -ne 0) { throw "重载客户端失败" }
py buildtools/build.py
if ($LASTEXITCODE -ne 0) { throw "构建失败" }
py buildtools/publish.py
if ($LASTEXITCODE -ne 0) { throw "交付验证失败" }
```

检查脚本会比较两轮日志里的测试包及本体 SHA-256、关服保存记录、重载断言和正式包每个条目的内容，并将实测记录与截图写入 `dist/`。退出对应 PCL 实例后可用 `py buildtools/publish.py install` 只更新扩展，已有同名旧包按哈希备份至 `build/previous/`。
