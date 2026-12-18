# 开发文档导航

玩家安装与游戏内操作见[仓库首页](../README.md)。开发时，先按功能查设计记录，再按[验证入口](../qa/README.md)找对应检查。

| 想查什么 | 从这里开始 |
| --- | --- |
| 指南针、工业内容、JEI 兼容 | [指南针](compass/README.md) · [工业](industry/README.md) · [JEI](jei/README.md) |
| 折距能源、储能和计价的历史恢复记录 | [Fold 恢复记录索引](fold-recovery/README.md) |
| 折向阵玩法、视觉与打印原型 | [折向阵](orbit/README.md) · [视觉](orbit/visuals.md) · [打印核心](orbit/printing/README.md) |
| 建造打印机、黑洞／白洞面板 | [建造打印机](printer/README.md) · [控制台](singularity/panel.md) |
| 历史版本的货栈与漏斗行为 | [Alpha 3 说明](versions/alpha3.md) |

## 正式源码和历史副本怎么区分？

- 修改模组时先看 [Java 主源码](../src/main/java/) 和[主资源](../src/main/resources/)。Gradle 的源码集配置见 [build.gradle](../build.gradle)。
- [staging/relay](../staging/relay/) 保存中继预研材料，不是第二套正式源码。它与主源码里都有结构类和端口资源，但同名贴图不全相同。比对历史时保留这套副本，不要整目录覆盖正式资源。
- 文档附带的演示与检查仍和对应功能放在一起。例如[打印演示](orbit/printing/demo/)和[打印检查](orbit/printing/qa/)都不属于正式 Java 源码。
