# 界流中继阵 · Forge 1.20.1 美术预研

推荐工程接入候选位于 `merge/src/main/resources`；这是共享端口合同，未写入模组主工程。另有独立端口草案位于 `src/main/resources`，**二选一，不要同时安装**。

## 共享端口合同（推荐）

| 方块 | 注册名 / 状态 | 美术说明 |
| --- | --- | --- |
| 框架、M | `void_aperture:reality_frame` | 沿用货栈实相框架。M 只是指定位置的一块普通完整方块，不含虫洞贴图、实体或单独注册。 |
| 端口 | `void_aperture:reality_port[facing,role]` | 旧 `unbound/input/output` 的 12 候选完全不动。新增 `relay_input/relay_output/fluid_input/fluid_output`，分别是箱进、箱出、水滴进、水滴出。未绑共用原来的空槽贴图。 |
| 控制器 | `void_aperture:relay_controller[facing,formed]` | 灰双断杆＝未成型，青双连杆＝已成型；不显示附带方向、速率、权限、连接或阻塞。与货栈单轨控制器明显不同。 |

朝向默认北 `-Z`。控制器的 `facing` 是玩家操作的机组正面；端口的 `facing` 是管路实际连接的**水平外侧面**，不是控制器的朝向。北面控制器下，左上侧口图符朝东（+X），右上侧口图符朝西（−X）；每 90° 同步旋转。视觉颜色和形状都不决定功能，进出是服务端对每口的配置。朝上、下、正背或内面都是无接口的金属板；中继卸货口底面无紫色箭头。旧货栈 `role=output` 的双面能力和美术表现不变，对中继不得复用该值。

底层 `FCF / FFF`，中层 `I.O / FMF`，顶层 `FFF / .F.`，斜线前为正面排，面向正面时自左至右。15 个实体格；M 为中层后排中央、挂锚朝后。端口位置字母是固定格位，不固定为输入或输出。两路可同向或反向，各口只能选一种介质和一种方向，不是两个双向端口。

## 合并与核对

1. 从该外部 staging 目录合并资源，确认对应 Java enum 首先存在。不要覆盖当前分支货栈候选。共享版本需要对一个现有文件 `blockstates/reality_port.json` 做变体扩充，共 28 个组合（原 12 个 + 新 16 个），其余均为 `relay_*` 新文件。若主工程已另改该 JSON，只补新 16 项，不要覆盖。没有新增 frame/port 物品模型、标签、翻译及配方。
2. `manifest.shared.sha256` 为 17 项资源校验清单（相对 `merge/src/main/resources`），`qa-shared.log` 为结果。工程与草案合同一致时，可运行 `python3 relay-art-stage/verify_resources.py --assets-only --jar <JAR绝对路径>` 逐字节验包。
3. `contract.shared.json` 和 `build_assets.py --contract … --out …` 可将新角色后缀名对齐工程，需使用新输出目录，防止过时文件残留。独立草案同理（`contract.json`），若选独立端口，`relay_port[facing,mode]` 的五种 mode 均为自己的模型，20 项资源和 28 个端口／控制器的视觉组合。
4. `界流中继阵-原生资源预览.png` 由校验器直接解出的模型可见面和纹理生成，仅证实原生 JSON 可表达该造型。没有启动 Minecraft，未验证实际能力、出货速率、重启或权限。暂不需要额外客户端渲染代码或 GUI 图片。
