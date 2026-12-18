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
        });
    }

    static final class BufferScreen extends AbstractContainerScreen<AnchorMenu> {
        static final ResourceLocation PANEL = ResourceLocation.fromNamespaceAndPath(VoidAperture.ID, "textures/gui/container/aperture_anchor.png");
        private final Button[] actions = new Button[3];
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
                actions[i] = addRenderableWidget(Button.builder(Component.literal(text),
                        btn -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                        .bounds(leftPos + 73 + i * 32, topPos + 3, 31, 15).build());
            }
        }
        @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
            g.blit(PANEL, leftPos, topPos, 0, 0, 176, 156);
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
            g.drawString(font, status, textX, topPos + 24, 0xffe5eef7, false);
            if (menu.synced() && (state == 1 || state == 2)) {
                String from = state == 1 ? "本端" : "对端";
                String to = state == 2 ? "本端" : "对端";
                g.drawString(font, font.plainSubstrByWidth(from, 25), leftPos + 27, topPos + 24, 0xffe5eef7, false);
                sprite(g, "direction", leftPos + 54, topPos + 25, 12, 7);
                g.drawString(font, font.plainSubstrByWidth(to, 27), leftPos + 69, topPos + 24, 0xffe5eef7, false);
            } else if (menu.synced() && menu.paused() && !menu.linked()) {
                g.drawString(font, "已暂停", leftPos + 27, topPos + 24, 0xffe5eef7, false);
            }
            int used = 0;
            for (int i = 0; i < 9; i++) if (menu.getSlot(i).hasItem()) used++;
            g.drawString(font, used + " / 9", leftPos + 140, topPos + 62, 0xff333340, false);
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
            renderBackground(g);
            super.render(g, x, y, partial);
            renderTooltip(g, x, y);
        }
    }
}
