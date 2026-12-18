# 验证入口

不同检查依赖不同环境，并非只看一个目录就覆盖了全部功能。以下是按改动范围选入口的索引，不是某个版本的测试通过记录。

| 要验证什么 | 入口 |
| --- | --- |
| Gradle 管理的离线检查 | [src/checks/java](../src/checks/java/)；[build.gradle](../build.gradle) 定义了 `verifyWarehouse`、`verifyWormLanes`、`verifyRelayStructure` 等任务。 |
| 单独的冒烟测试模组 | [src/smoke](../src/smoke/)；`smokeJar` 负责打测试包，构建出包不等于游戏内验证通过。 |
| Fold 恢复、分层蓝图 | [Fold 检查](fold-recovery/) · [蓝图检查](layer-blueprint/README.md) |
| 打印机恢复、终端 | [打印机恢复记录](printer-recovery/RECONSTRUCTION.md) · [终端检查说明](terminal/README.md) |
| 折向阵打印原型 | [原型说明](../docs/orbit/printing/README.md) · [同目录的检查](../docs/orbit/printing/qa/) |
| 折向阵正式生产 | [四席调度离线回归与游戏验收](orbit-scheduling/README.md) |
