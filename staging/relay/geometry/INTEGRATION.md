# 界流中继阵 · 纯 Java 定位／结构校验交接

只复制 `src/main/java/dev/voidaperture/RelayStructure.java` 到下一版工作树。没有外部依赖、Minecraft import、状态写入和区块票。自测为 `sh test.sh`，Forge 集成和实机未运行。

以控制器方块坐标为原点，面对该机组时正常站在正面看向内部。正面为北时，玩家左为 +X、右为 −X、后为 +Z；只旋转四水平向，不镜像。薄面挂锚 M 是普通实相框架（中层后中）的物理背面，不检查 M 后方有无锚、接口是否授权或是否联网。

- 底层排布 `FCF / FFF`；中层 `I.O / FMF`；顶层 `FFF / .F.`。当前 15 个物理格，3 点不认领、不读取、不要求空气。
- `Plan.left()/right()` 返回端口位置和所需朝外的面。左右格位不等于物流角色。 `Plan.mount()` 返回锚点预期宿主块与背面。 `Plan.claims()` 是按 X/Y/Z 字典序排列的 15 格，可由服务端声明；此类不做认领。
- `Plan.chunks()` 是去重的自然区块坐标（负坐标按向下整除），一至四个。按共享区块管理器检查。
- `inspect(plan, access, EXACT)` 默认为运行检查，要求两端口朝外及 BE 存在。若选择 `NORMALIZE_ON_FORM`，必须在成功提交成型时把这两口旋到 plan 中的指定面，再使线路可用。控制器始终必须对齐；默认请使用严格模式。
- 对 Adapter：服务端同一线程运行。边界含维度高度与 WorldBorder，不访问区块。 `loaded` 只调用 `level.getChunkSource().getChunkNow(cx,cz) != null`。 `readLoaded` 载入探针判定后仍从 `getChunkNow` 的已载入 LevelChunk 读取 `getBlockState`，只需端口 BE 时用 `getBlockEntity(BlockPos, LevelChunk.EntityCreationType.CHECK)`，不得走可创建／票据的普通世界取块入口。已经卸载返回 null，不混同空气。
- 边界阻止越界；按去重后的区块优先反馈卸载，卸载不是解体。随后用 in-memory claims 索引检查不同机器/控制器，最后逐格检查真实方块、方向及端口 BE。纯结果不写库存、权限及进度。即使探针后有区块离开，最终只回卸载错误，避免根据不完整快照清库存。成型提交、失效、断件、权限、换向等仍由工程负责，未获允许不得暴露物流接口。
