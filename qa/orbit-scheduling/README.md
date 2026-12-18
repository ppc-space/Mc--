# 穹轨：离线回归和进服验收

这里只验证能脱离 Forge 运行的真实 Java 类。测试不会启动 Minecraft、读取世界存档或访问网络。

## 离线复跑（JDK 17）

从仓库根目录执行，编译输出放在仓库外。Bash 示例：

```bash
out="$(mktemp -d)"
src=src/main/java/dev/voidaperture
qa=qa/orbit-scheduling
javac -proc:none --release 17 -d "$out" "$src/orbit/OrbitShape.java" "$src/orbit/OrbitProduction.java" "$src/orbitprint/Blueprint.java" "$src/orbit/OrbitSeatRotation.java" "$qa/OrbitBaselineCheck.java" "$qa/OrbitSeatRotationCheck.java"
java -cp "$out" OrbitBaselineCheck
java -cp "$out" OrbitSeatRotationCheck
```

云端实际是 JDK 21 运行时，保留了编译模块但没有 `javac` 启动器和 Java 17 符号表。实际执行上面两次测试时，把编译命令开头的 `javac -proc:none --release 17` 替换成了 `java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -source 17 -target 17`。这样能验证 Java 17 源语法／字节码，但不能替代真正 JDK 17 上的 Forge 构建。

| 回归 | 实际执行 | 未覆盖 |
| --- | --- | --- |
| 打印结构、生产账本 | 现有 R6 蓝图：四朝向不重叠、核心预留、已付材料和单格补打；四臂的物品与流体账本：重复/逆序 tick、封锁、满仓、整桶、退样、离线不追产 | 真实方块、方块实体、背包、NBT、服务端保护事件 |
| 每维度四席 | 生产用轮转器，每轮最多四次成功；主人、站点、臂轮换；阻塞/恢复、空名单和站点移除；把调度器接到实际生产账本，验证两座各四臂运行 80 tick 后，各真实账本只进 4 批 | Forge 的真实可用条件与扣能回调；此处由可控假回调代替 |

## 游戏内验收（待做，不表示通过）

用测试存档的副本，不要用主存档。记录 Minecraft、Forge、JDK、模组版本和测试前后的库存/能量。

- **成型到生产**：用已有打印核心成型，从横梁主控进入四臂面板；做一次物品和水样生产，核对真实库存、扣能与可提取的整桶。
- **公平与恢复**：两名玩家同时在线，一个人三座、一个人一座，各臂有可用样本、足够能量且及时清空缓存。持续记录两人的有效推进，而非只看灯光。暂停部分臂、让一处缺能，检查其余可用臂继续工作；恢复后原臂重新得到轮次。
- **失去生产条件**：移除已成型结构的一个计费构件；确认结构失效时不再结算产出或扣能，修复并重新成型才恢复。非拥有者、旁观者不应能改变生产样本。
- **重载**：在周期中途保存，正常关服后重启。比对已投入样本、库存、进度、真实能量；确认同一已完成周期不重复收费/出货。离线期间不应补发生产。若有旧版打印站，另外在旧存档副本验证主控迁移。
- **客户端表现**：分别用「全部」「减少」「最少」粒子档查看四种朝向。未成型蓝图保持可见，成型实体仍可交互；减少档的主轨光效保持闭合，最少档隐藏纯装饰。不以肉眼观察代替帧率测量。
