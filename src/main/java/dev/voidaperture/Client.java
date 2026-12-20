package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = VoidAperture.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class Client {
    @SubscribeEvent public static void setup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            CompassClient.register();
            MenuScreens.register(VoidAperture.SMITHING.get(), SmithingScreen::new);
            MenuScreens.register(VoidAperture.BUFFER.get(), BufferScreen::new);
            MenuScreens.register(VoidAperture.WORM_MENU.get(), WormScreen::new);
            MenuScreens.register(VoidAperture.RELAY_MENU.get(), RelayScreen::new);
            MenuScreens.register(VoidAperture.SINGULARITY_MENU.get(), SingularityScreen::new);
            MenuScreens.register(VoidAperture.WAREHOUSE_MENU.get(), WarehouseScreen::new);
            MenuScreens.register(LayerBlueprintMenu.TYPE.get(), LayerBlueprintScreen::new);
            MenuScreens.register(DeviceOptions.TYPE.get(),DeviceOptionsScreen::new);
        });
    }

    static final class BufferScreen extends AbstractContainerScreen<AnchorMenu> {
        private final Button[] actions = new Button[4];
        BufferScreen(AnchorMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
            imageHeight = 156;
            inventoryLabelY = 62;
        }
        @Override protected void init() {
            super.init();
            for (int i = 0; i < 3; i++) {
                int action = i;
                String text = i == 0 ? "配对" : i == 1 ? "暂停" : "解链";
                actions[i] = addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(text),
                        btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                        .bounds(leftPos + 73 + i * 32, topPos + 3, 31, 15).build());
            }
            actions[3]=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("仓储"),
                    btn->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,3))
                    .bounds(leftPos+28,topPos+20,70,16).build());
        }
        @Override protected void renderLabels(GuiGraphics g,int x,int y){
            g.drawString(font,title,titleLabelX,titleLabelY,ConsolePalette.TEXT,false);
            g.drawString(font,playerInventoryTitle,inventoryLabelX,inventoryLabelY,ConsolePalette.MUTED,false);
        }
        @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
            g.fill(leftPos,topPos,leftPos+176,topPos+156,ConsolePalette.EDGE);
            g.fill(leftPos+1,topPos+1,leftPos+175,topPos+155,ConsolePalette.PANEL);
            g.fill(leftPos+2,topPos+19,leftPos+174,topPos+37,ConsolePalette.HEADER);
            for(var slot:menu.slots){
                int sx=leftPos+slot.x,sy=topPos+slot.y;
                g.fill(sx-1,sy-1,sx+17,sy+17,ConsolePalette.LINE);
                g.fill(sx,sy,sx+16,sy+16,ConsolePalette.HEADER);
            }
            int state = menu.state();
            String key = Controls.TEXTURES[state];
            g.blit(ResourceLocation.fromNamespaceAndPath(VoidAperture.ID, "textures/aperture/anchor_" + key + ".png"),
                    leftPos + 9, topPos + 20, 0, 0, 16, 16, 16, 16);
            String status = menu.synced() ? Controls.LABELS[state] : "同步中";
            int w = font.width(status);
            if (w > 52) {
                status = switch (state) { case 5 -> "离线"; case 6 -> "满仓"; case 4 -> "失效"; default -> status; };
                w = font.width(status);
            }
            int textX = leftPos + 164 - w;
            sprite(g, key, textX - 10, topPos + 24, 8, 8);
            g.drawString(font, status, textX, topPos + 24, ConsolePalette.TEXT, false);
            if(menu.mode()!=SupplyMode.BUFFER){
                String line=menu.paused()?"已暂停":state==5?"等待加载":menu.recent()>0?
                        "上次 "+menu.recent()+(menu.mode()==SupplyMode.POWER?" 点":" 件"):"等待需求";
                g.drawString(font,line,leftPos+62,topPos+62,ConsolePalette.TEXT,false);
                if(!menu.acceptsItems())for(int i=0;i<9;i++)if(!menu.getSlot(i).hasItem())
                    g.fill(leftPos+8+i*18,topPos+41,leftPos+24+i*18,topPos+57,0x660c1824);
            }
            int used = 0;
            for (int i = 0; i < 9; i++) if (menu.getSlot(i).hasItem()) used++;
            g.drawString(font, used + " / 9", leftPos + 140, topPos + 62, ConsolePalette.TEXT, false);
        }
        private void sprite(GuiGraphics g, String name, int x, int y, int width, int height) {
            var texture = ResourceLocation.fromNamespaceAndPath(VoidAperture.ID, "textures/gui/sprites/anchor_" + name + ".png");
            g.blit(texture, x, y, 0, 0, width, height, width, height);
        }
        @Override public void render(GuiGraphics g, int x, int y, float partial) {
            actions[0].active = menu.synced() && !menu.linked();
            actions[1].active = menu.synced() && (!menu.paused() || menu.linked());
            actions[1].setMessage(Component.literal(menu.paused() && menu.linked() ? "恢复" : "暂停"));
            actions[2].active = menu.synced() && menu.linked() && menu.paused();
            actions[3].active=menu.synced()&&menu.linked()&&menu.state()!=5&&menu.getCarried().isEmpty();
            var mode=menu.mode();
            String tone=mode==SupplyMode.POWER?"§e":mode==SupplyMode.FEED?"§a":"§b";
            actions[3].setMessage(Component.literal(menu.linked()?tone+mode.label+" §f"+(menu.source()?"发 →":"→ 收"):"自动识别"));
            renderBackground(g);
            super.render(g, x, y, partial);
            renderTooltip(g, x, y);
            if(actions[3].isHovered()){
                String hint=switch(mode){
                    case BUFFER->"两端九格仓之间每秒传送 8 件";
                    case FEED->"按接收机订单补料，每秒最多 8 件";
                    case POWER->"向储能设备或有材料的运行中机器送能";
                };
                String help=!menu.linked()?"在发送端和接收端依次点配对":switch(mode){
                    case BUFFER->"点击切换此连接支持的模式";
                    case FEED->"从发送仓、单箱、木桶或机器成品槽取料";
                    case POWER->"发电机须启用挂洞面的自动送能";
                };
                g.renderComponentTooltip(font,java.util.List.of(Component.literal(hint),Component.literal(help),
                    Component.literal("§7同维度 256 格 · 两端需加载")),x,y);
            }
        }
    }
}
