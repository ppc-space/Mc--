## Dev.5.5 折跃站创造预览

适用于 Minecraft Java 1.20.1、Forge 47.4.28、Java 17。基于 Dev.5.4。下载 JAR 后替换原有虚空孔隙版本，客户端和服务器保持一致。建议用创造测试世界。离线演示 ZIP 解压后双击「折跃站演示.html」，视频可单独观看。

**本版演示选址、覆盖、绑定和光效。整阵是投影，无碰撞、无产出，不占用真实结构格，也不扣原料或折能。** 链接站只模拟供料状态。原有打印机的建造、生产与拆机逻辑保持不变。完整生存机制仍在设计稿中。

### 最短体验路径

1. 在创造模式的功能方块栏找到折跃站、链接站、能量水晶。也可使用下方命令。
2. 面朝空地放折跃站，主副手留空。右击一次展开投影，默认阵心在前方 17 格。再右击看 2.2 秒的光束降临与四塔成型。建议飞到斜上方观察。
3. 机身稳定后再右击，逆向回收，投影消失。演出中不接受重复操作。下一次右击可重新展开。
4. 可选配对。先展开投影，再空手右击自己放置的链接站即可模拟原料就绪。距离不超过 256 格，同维度，重复右击解除。单站也可独立看演出。

```mcfunction
/give @s void_aperture:warp_station
/give @s void_aperture:link_station
/give @s void_aperture:field_crystal 2
```

### 复现能量场边界

- 在投影阶段潜行空手右击折跃站，阵心距站依次切换 17、32、33 格。红色构件表示越界。
- 以朝东放置为例，从站位向东数 28 格，再分别向北、南各数 15 格，同高各放一颗水晶。先选中折跃站，再空手右击每颗水晶绑定。按相对坐标计算，两颗水晶位于 (+28, 0, −15) 和 (+28, 0, +15)。
- 距站 32 格时，未绑定有 1,237 格越界，仅北侧有 348 格越界，两颗齐全后可以确认。切到 33 格后应有 10 格越界。水晶支持 24 至 32 格的水平放置距离、高差不超过 8 格，每站最多四颗。
- 预览只检查能量场，不检查真实建筑障碍。设备需要同一玩家放置，所在区块需要已加载。成型后解绑水晶不影响静默展示。

已通过 Gradle 离线构建、已有回归、28 组范围检查和离线网页交互检查。未启动 Minecraft 实测。

### 设计和复现

- [完整玩法草案](design.md) 包含未来的生存成本、权限与回收规则。网页提供模拟材料提交和换址，游戏内本版只实现上面的创造预览。
- 在仓库根目录运行 `node docs/warp/source/build.mjs`，输出位于 `build/warp/`。生成的语言文件是新增条目，合入整包时保留原有翻译。Three.js 及其许可取自同仓库的 `docs/orbit/printing/demo`。
- [PixelFX](https://github.com/patch-gg/pixelfx) 基准提交 5294518。将 `PixelFX/orbit-descent.js` 放入该仓库的 `src/fx/scifi`，运行 `node tools/render.mjs scifi/orbit-descent --sheet` 和 `node tools/check.mjs scifi/orbit-descent`。PNG 在模组中命名为 `textures/effect/orbit_descent.png`。参考仓库的 warp-in、warp-out、teleporter-pad 与 [Holy Light](https://www.spritefusion.com/pixel-art-vfx/holy-light)，许可见 [PixelFX/LICENSE](PixelFX/LICENSE)。
- 动画为 30 帧每秒，包含起止空帧共 67 帧。每帧 160 × 192，原点 (80, 162)，图集 9 列 8 行。服务器按 44 刻同步，两端分别正放和反放。客户端按当前时间选择帧和建筑层，扫描环按世界坐标绘制。设备模型为静态方块，网页的悬浮微动只用于图鉴。
- 运行 `gradlew.bat build` 构建模组，额外的几何检查入口为 `src/checks/java/dev/voidaperture/orbitprint/WarpLayoutCheck.java`，可与 Blueprint、WarpLayout 一同用 Java 17 独立编译执行。
