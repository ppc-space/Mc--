# 多方块投影施工 · 货栈独立验收版

这是通用施工服务的第一个纵向功能切片。它不属于已发布的 .3/.4，不能称为五套完工。Forge 47.4.28／Minecraft 1.20.1／Java 17。只在隔离测试服启用 `-Dva.experimentalMultiblockPrinter=true`，默认关闭；客户端不用同名 JVM 开关。勿在已玩的世界启用。

## 先手搭核心，再在货栈菜单施工

1. 正常生存取得并亲手放置折距货栈控制器；它决定朝向和权限，不是额外的一格。站近了空手右击。
2. 点击「投影预览」，背包数和缺件分列。只有自己能看到空格的角粒子；关闭界面仍可走到标记处手搭。红色阻挡标记不代表替换指令。
3. 缺件不超过普通结构框架及端口，主背包物品齐备才能按「逐格打印」。每 5 有效刻最多放一格并扣对应的一个实际材料；已放正确格不扣，同一身份不能并行开两单。
4. 离开控制器、掉线、未加载、保护、缺料或错块停止；修好条件后在同进程恢复。不替换错块、流体或容器，不加载区块。取消保留已装方块，不退还已消耗材料。
5. 施工不自动成型、挂锚、配对或授权自动化。按现有「检查成型」，并按正常步骤绑定，既有授权开关才启停原货栈功能。

## 独立开发接口与边界

`BuildPrinter.Blueprint` 是每次服务器从实际核心计算出的固定向量、实体和计划。坐标均在服务器解析；`Cell` 区分打印、只核对现有功能块、只查净空和未认领。结构适配应从本身成型模板派生，禁止客户端提交任意块、任意 NBT 或配置。只有逐项审计过、可从普通真方块购买的空结构块能放置；Core／独立设备必须先按既有规则放现有对象。先选下层，再作用于上层；额外臂今后作为独立选项。

施工跨进程证据为世界数据目录下单独 `.pending` 记录。区块 NBT 和玩家背包文件并不是同一个原子事务，故此实验版**在任何重启后冻结此前开过施工的核心**，没有自动重试、退款或强制恢复按钮；记录留现场供管理员核账，不能用删除标记冒称事务恢复。仅限隔离世界、待另做断电／核账流程批准后才可默认开放。已经实际成型的设备原有操作、挂锚、出货权限不受施工标记影响。试验版尚不承诺原版或第三方领地模组增强权限之外的兼容、多人领地整套测试、Layer GUI、远视距立体半透明轮廓。预览只有粒子，不是借几何造假块。

`qa/printer` 是独立 scripted ServerPlayer 的真服入口测试，不进生产 JAR。测试没有登录真实账号或跑多人；用临时原版测试材料。正常停服与同档冷启动脚本校验两个精确包的哈希。

## Additional experimental adapters

- The fitted singularity's existing player-placed core/ledger is the anchor. Printer uses the original oriented SingularityShape: 41 frames, two real ports, four focusing lenses, the existing core, and five mandatory empty optical cells. It cannot create a core, gate, receipt, stock or specimen. Preview/build actions are separate from the original form and mode controls. The current kit item has no persisted receipt identity; the standard survival receipt/kit path is unchanged, and this adapter does not establish provenance for operator-granted kits or existing ordinary stacks.
- Orbit uses the checked-in OrbitShape CSV only. East starter is Hub+E (302 frames, eight focusers, one beacon, the existing core and 474 empty cells); a later branch retains the shared hub and adds 128 frames, eight focusers and one beacon. The first alignment uses the normal chunk-center rule. Place the core in survival in the current process and use Register with the real unspent Hollow receipt in main or offhand. This session-only permission neither spends anything nor creates a formal station, arm, port, sample or production claim. The same receipt must remain held during the initial print. Once complete, put it in main hand and use the original East Assemble action, which still performs the full shape audit and single receipt debit. Existing manually assembled stations and manual first-arm standalone configuration remain supported. Already installed branches are not eligible for automatic repair from the expansion screen. For older unformed cores or a cold restart, the manual first-arm path remains available; permission alone does not persist or create a station. New Orbit placement does not force chunk loading.
- Keep the experimental flag off for public release until graphical client coverage and interruption/freeze behavior are accepted. Do not advertise mid-build restart resume or atomic cross-save recovery. Selecting a different arm will not resume/pause/cancel the former arm's job; reselect the original scope.
