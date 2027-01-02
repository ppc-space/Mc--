package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.SmithingScreen;
import net.minecraft.network.chat.Component;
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
            MenuScreens.register(R2.VAULT.get(),R2VaultScreen::new);
            MenuScreens.register(R2.FACTORY.get(),FactoryScreen::new);
            MenuScreens.register(R2.GRID.get(),R2Screen::new);
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(R2.MAP.get(),ctx->new R2Renderer());
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(R2.TYPE.get(),ctx->new R2Renderer());
            MenuScreens.register(VoidAperture.SMITHING.get(), SmithingScreen::new);
            MenuScreens.register(VoidAperture.BUFFER.get(), BufferScreen::new);
            MenuScreens.register(VoidAperture.WORM_MENU.get(), WormScreen::new);
            MenuScreens.register(VoidAperture.RELAY_MENU.get(), RelayScreen::new);
            MenuScreens.register(VoidAperture.SINGULARITY_MENU.get(), SingularityScreen::new);
            MenuScreens.register(VoidAperture.WAREHOUSE_MENU.get(), WarehouseScreen::new);
            MenuScreens.register(LayerBlueprintMenu.TYPE.get(), LayerBlueprintScreen::new);
            MenuScreens.register(DeviceOptions.TYPE.get(),DeviceOptionsScreen::new);
            MenuScreens.register(HollowJournal.TYPE.get(), HollowJournalScreen::new);
        });
    }

    static final class BufferScreen extends AbstractContainerScreen<AnchorMenu> {
        private final Button[] actions = new Button[3+SupplyMode.values().length];
        private final Button[] industrial=new Button[8];
        BufferScreen(AnchorMenu menu, Inventory inventory, Component title) {
            super(menu, inventory, title);
            imageHeight = 221;
            inventoryLabelY = 88;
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
            for(int i=0;i<8;i++){
                int action=10+i;
                industrial[i]=addRenderableWidget(DaylightButton.make(Component.literal(new String[]{"供能","物品","统储","接收","确认","停/开","换向","解绑"}[i]),
                    btn->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action))
                    .bounds(leftPos+5+i%4*42,topPos+181+i/4*18,40,16).build());
            }
            for(var mode:SupplyMode.values()){
                if(!mode.freight())continue;
                int id=3+mode.ordinal();
                actions[id]=addRenderableWidget(DaylightButton.make(Component.literal(mode==SupplyMode.BUFFER?"普通传物":"耗能快运"),
                    btn->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
                    .bounds(leftPos+(mode==SupplyMode.BUFFER?7:89),topPos+20,80,16).build());
            }
        }
        @Override protected void renderLabels(GuiGraphics g,int x,int y){
            g.drawString(font,title,titleLabelX,titleLabelY,ConsolePalette.TEXT,false);
            g.drawString(font,playerInventoryTitle,inventoryLabelX,inventoryLabelY,ConsolePalette.MUTED,false);
        }
        @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
            g.fill(leftPos,topPos,leftPos+176,topPos+221,ConsolePalette.EDGE);
            g.fill(leftPos+1,topPos+1,leftPos+175,topPos+220,ConsolePalette.PANEL);
            g.fill(leftPos+2,topPos+19,leftPos+174,topPos+37,ConsolePalette.HEADER);
            if(!menu.mode().freight()){
                String caption=menu.mode()==SupplyMode.POWER?"折跃能传输 · 发电或储能":"按订单供料 · 每秒最多 8 件";
                g.drawCenteredString(font,caption,leftPos+88,topPos+24,ConsolePalette.CYAN);
            }
            for(var slot:menu.slots){
                int sx=leftPos+slot.x,sy=topPos+slot.y;
                g.fill(sx-1,sy-1,sx+17,sy+17,ConsolePalette.LINE);
                g.fill(sx,sy,sx+16,sy+16,ConsolePalette.HEADER);
            }
            int state=menu.state();
            ApertureRenderer.icon(g,leftPos+6,topPos+38,12,Visuals.style(false,menu.mode(),state));
            if(menu.route.get(0)>0){
                g.drawString(font,"工业线路 · "+FactoryLink.LABEL[menu.route.get(0)]+(menu.route.get(1)>0?" → 发送":" ← 接收"),leftPos+20,topPos+40,ConsolePalette.CYAN,false);
                String hint=menu.stationPower()>=0?"折跃站 "+menu.stationPower()+" / 4800 折能":
                    menu.recent()>0?"上次传输 "+menu.recent()+(menu.powerFlow()?" 折能":" 件"):
                    menu.stationSupply()?"折跃站 · 按当前工单取料":menu.route.get(0)==2?"挂洞面设为出料 → 进料":"已配对 · 下方管理线路";
                g.drawString(font,menu.route.get(2)>0?"已暂停 · 可换向或解绑":hint,leftPos+8,topPos+53,ConsolePalette.TEXT,false);
                return;
            }
            String status=!menu.synced()?"同步中":!menu.linked()?"先配发送端，再配接收端":
                (menu.source()?"发送":"接收")+" · "+(menu.stationPower()>=0?"直充":menu.stationSupply()?"工单取料":menu.mode().label)+" · "+Controls.LABELS[state];
            g.drawString(font,status,leftPos+20,topPos+40,ConsolePalette.TEXT,false);
            String line=!menu.linked()?"两端需同维，距离不超过 256 格":
                state==5?"等待对端区块加载":menu.paused()?"恢复后继续传输":
                menu.stationPower()>=0?"折跃站 "+menu.stationPower()+" / 4800 折能":
                state==6?"接收仓无可用空间":menu.recent()>0?
                "上次传输 "+menu.recent()+(menu.powerFlow()?" 折能":" 件"):
                menu.detail()!=MachineLink.Status.OK?menu.detail().text:menu.stationSupply()?"折跃站 · 按当前工单取料":switch(menu.mode()){
                    case BUFFER->"普通传物 · 每秒最多 8 件";
                    case EXPRESS->"每批 4 折跃能 · 最多 32 件";
                    case POWER->"等待发送端供能";
                    case FEED->"等待接收机订单和原料";
                };
            g.drawString(font,line,leftPos+8,topPos+53,ConsolePalette.MUTED,false);
            if(!menu.acceptsItems())for(int i=0;i<9;i++)if(!menu.getSlot(i).hasItem())
                g.fill(leftPos+8+i*18,topPos+67,leftPos+24+i*18,topPos+83,0x660c1824);
            if(!menu.acceptsItems()&&menu.slots.subList(0,9).stream().noneMatch(s->s.hasItem())){
                g.fill(leftPos+7,topPos+66,leftPos+169,topPos+84,ConsolePalette.HEADER);
                String help=menu.mode()==SupplyMode.POWER?"发电机需开启挂洞面送能":"接收端请挂在加工机上";
                g.drawCenteredString(font,help,leftPos+88,topPos+71,ConsolePalette.MUTED);
                return;
            }
            int used=0;
            for(int i=0;i<9;i++)if(menu.getSlot(i).hasItem())used++;
            g.drawString(font,used+" / 9",leftPos+140,topPos+88,ConsolePalette.TEXT,false);
        }
        @Override public void render(GuiGraphics g, int x, int y, float partial) {
            boolean routed=menu.route.get(0)>0;
            boolean stopped=menu.route.get(2)>0;
            for(int i=0;i<industrial.length;i++){
                var b=industrial[i];
                b.visible=menu.synced()&&(routed?i>=5:!menu.linked()&&menu.mode()==SupplyMode.BUFFER&&(i<=4||i==7));
                b.active=menu.getCarried().isEmpty()&&(!routed||i==5||stopped);
            }
            industrial[5].setMessage(Component.literal(stopped?"恢复":"暂停"));
            industrial[7].setMessage(Component.literal(routed?"解绑":"取消配对"));
            actions[0].visible=!routed&&!menu.linked();
            actions[1].visible=!routed;
            actions[2].visible=!routed&&menu.linked();
            ((DaylightButton)actions[0]).selected(actions[0].visible);
            actions[0].active = menu.synced() && !menu.linked();
            actions[1].active = menu.synced() && (!menu.paused() || menu.linked());
            actions[1].setMessage(Component.literal(menu.paused() && menu.linked() ? "恢复" : "暂停"));
            actions[2].active = menu.synced() && menu.linked() && menu.paused();
            for(var mode:SupplyMode.values()){
                if(!mode.freight())continue;
                var button=(DaylightButton)actions[3+mode.ordinal()];
                button.visible=menu.synced()&&menu.linked()&&menu.mode().freight()&&!routed;
                button.selected(menu.linked()&&menu.mode()==mode);
                button.active=menu.synced()&&menu.linked()&&menu.state()!=5&&menu.getCarried().isEmpty()
                    &&!menu.blocked(mode).blocksSelection();
            }
            renderBackground(g);
            super.render(g,x,y,partial);
            renderTooltip(g,x,y);
            for(var mode:SupplyMode.values())if(mode.freight()&&menu.mode().freight()&&actions[3+mode.ordinal()].visible&&actions[3+mode.ordinal()].isHovered()){
                String hint=mode==SupplyMode.BUFFER?"每秒传送最多 8 件，不耗能":"每秒最多 32 件，成功一批扣 4 折跃能";
                String help=mode==SupplyMode.BUFFER?"九格仓互传，机器挂洞面出料 → 进料自动传输":"从发送端储能设备扣能，空仓或满仓不扣";
                String extra=!menu.linked()?"先配对发送端，再配对接收端":
                    menu.state()==5?"等待对端加载":!menu.getCarried().isEmpty()?"先放下鼠标上的物品":
                    menu.blocked(mode).blocksSelection()?"§c"+menu.blocked(mode).text:
                    mode==SupplyMode.EXPRESS?
                    "储能设备可直接挂洞，也可紧贴支撑方块背面":"同维度 256 格内，两端需加载";
                g.renderComponentTooltip(font,java.util.List.of(Component.literal(hint),Component.literal(help),
                    Component.literal("§7"+extra)),x,y);
            }
        }
    }
}
