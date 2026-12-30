package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;

import static dev.voidaperture.WormMenu.*;

final class WormScreen extends AbstractContainerScreen<WormMenu> {
    private static final int WIDTH = 308, HEIGHT = 224;
    private static final int EDGE = ConsolePalette.EDGE, PANEL = ConsolePalette.CARD, METAL = ConsolePalette.HEADER,
            STEEL = ConsolePalette.MUTED, BEVEL = ConsolePalette.LINE, TEXT = ConsolePalette.TEXT, ACCENT = ConsolePalette.ACCENT,
            MILD = ConsolePalette.MUTED, MINT = ConsolePalette.CYAN, BLUE = ConsolePalette.BLUE, ALERT = ConsolePalette.ALERT;
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(
            VoidAperture.ID, "textures/aperture/anchor_idle.png");
    private static final int[] BX = {9,184,184,242,242,92,184,242,184,9,35,9,92,184};
    private static final int[] BY = {191,67,139,67,139,191,164,164,191,89,89,211,211,211};
    private static final int[] BW = {79,54,54,54,54,79,54,54,112,22,22,79,79,112};
    private static final String[] TIPS = {
        "登记后，去另一只虫洞配对。支持同维和跨维。重复按本端会取消登记。对端未加载只保存意向。",
        "仅暂停或恢复物品通道，不改变流体通道。",
        "仅暂停或恢复流体通道，不改变物品通道。",
        "暂停物品并结清在途后，才能改物品方向。",
        "暂停流体并结清在途后，才能改流体方向。",
        "可取消等待中的意向。已连通时先暂停两路；两端现有货物仍保留。",
        "主手只放一只水桶或岩浆桶。本端须能完整接下 1,000 mB，拒绝时桶不变。",
        "主手只放一只空桶。需本端至少 1,000 mB，拒绝时桶不变。",
        "双停、清空本地物品与罐后，扣空木箱和稳定碎片各 1，扩到 18 格；不加速。",
        "上一页。","下一页。","左键勾选多个背包堆。",
        "按本端可容纳数量收料，余量留在原槽。入仓不等于送达。",
        "实验高阶须双停；原货物和连线保留。集流需2同化碎片/4框架/1比较器，广域需4同化组件/8框架/2末影之眼并运行白洞。"
    };
    private final Inventory inventory;
    private final Button[] buttons = new Button[BW.length];

    WormScreen(WormMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.inventory = inventory;
        imageWidth = WIDTH;
        imageHeight = HEIGHT;
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < buttons.length; i++) {
            int action = i;
            Button b = dev.voidaperture.DaylightButton.make(Component.literal(buttonText(i)), ignored -> {
                if (minecraft.gameMode != null && menu.suggests(action, hand()))
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
            }).bounds(leftPos + BX[i], topPos + BY[i], BW[i], i>=BULK_MODE?12:i>=PAGE_LEFT?14:18).build();
            b.setTooltip(Tooltip.create(Component.literal(TIPS[i])));
            b.setTooltipDelay(250);
            b.active = menu.suggests(i, hand());
            buttons[i] = addRenderableWidget(b);
        }
    }

    private ItemStack hand() { return inventory.player.getMainHandItem(); }

    private String buttonText(int index) {
        return switch (index) {
            case LINK -> menu.has(FIRST) ? "取消登记" : menu.has(SECOND) ? "连接首端" : "登记首端";
            case ITEM_PAUSE -> menu.has(ITEM_STOP) ? "恢复物品" : "暂停物品";
            case FLUID_PAUSE -> menu.has(FLUID_STOP) ? "恢复流体" : "暂停流体";
            case ITEM_FLIP -> "物品换向";
            case FLUID_FLIP -> "流体换向";
            case UNLINK -> menu.has(INTENT) ? "取消意向" : "解除连线";
            case FILL_TANK -> "存入整桶";
            case DRAIN_TANK -> "取出整桶";
            case EXPAND -> menu.has(EXPANDED) ? "当前容量 · "+menu.visibleSize()+" 格" : "扩容至 18 格";
            case PAGE_LEFT -> "<";
            case PAGE_RIGHT -> ">";
            case BULK_MODE -> menu.selecting()?"取消勾选":"选择多组";
            case BULK_COMMIT -> "提交所选";
            case TIER_UP -> menu.visibleSize()==27?"升级广域 · 54 格":"升级集流 · 27 格";
            default -> "";
        };
    }

    private String lineStatus() {
        if (!menu.has(SYNC)) return "同步本端状态…";
        if (menu.has(INTENT)) return "等待对端 · 仅保存连线意向";
        if (menu.has(CONNECTED)) {
            if (!menu.has(READY)) return "已配对 · 等待对端加载或就绪";
            return menu.bothStopped() ? "已配对 · 两路已暂停" : "已配对 · 两种介质各走一向";
        }
        return menu.has(FIRST) ? "已登记 · 到另一只虫洞点连接首端" : menu.has(SECOND) ? "首端已登记 · 点击连接首端" : "先登记首端，再选另一只虫洞（可跨维）";
    }

    private String tankName() {
        if (menu.amount() == 0) return "空罐";
        var fluid = BuiltInRegistries.FLUID.byId(menu.fluidId());
        if (fluid == null || fluid == Fluids.EMPTY) return "单液罐";
        return Component.translatable(fluid.getFluidType().getDescriptionId()).getString();
    }

    private void text(GuiGraphics g, String value, int x, int y, int width, int argb) {
        g.drawString(font, font.plainSubstrByWidth(value, width), x, y, argb, false);
    }

    private void right(GuiGraphics g, String value, int edge, int y, int width, int argb) {
        String clipped = font.plainSubstrByWidth(value, width);
        text(g, clipped, edge - font.width(clipped), y, width, argb);
    }

    private static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, ConsolePalette.LINE);
        g.fill(x, y, x + w - 1, y + h - 1, BEVEL);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, EDGE);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }

    private void slotWell(GuiGraphics g, int x, int y, boolean active) {
        g.fill(x - 1, y - 1, x + 17, y + 17, ConsolePalette.LINE);
        g.fill(x - 1, y - 1, x + 16, y + 16, STEEL);
        g.fill(x, y, x + 16, y + 16, active ? BEVEL : ConsolePalette.LINE);
        if (!active) {
            g.fill(x + 5, y + 7, x + 11, y + 12, PANEL);
            g.fill(x + 6, y + 5, x + 10, y + 7, MILD);
        }
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x + 3, y + 4, x + WIDTH + 3, y + HEIGHT + 4, 0x77000000);
        g.fill(x, y, x + WIDTH, y + HEIGHT, EDGE);
        g.fill(x + 2, y + 2, x + WIDTH - 2, y + HEIGHT - 2, BEVEL);
        g.fill(x + 2, y + 2, x + WIDTH - 4, y + HEIGHT - 4, ConsolePalette.LINE);
        g.fill(x + 4, y + 4, x + WIDTH - 4, y + HEIGHT - 4, METAL);
        g.fill(x + 1, y + 19, x + 4, y + 25, ACCENT);
        g.fill(x + WIDTH - 4, y + 19, x + WIDTH - 1, y + 25, ACCENT);
        g.blit(ICON, x + 9, y + 6, 0, 0, 16, 16, 16, 16);
        inset(g, x + 8, y + 22, 292, 16);
        inset(g, x + 179, y + 40, 122, 49);
        inset(g, x + 179, y + 94, 122, 67);
        for (int i = 0; i < PAGE_SLOTS; i++)
            slotWell(g, x + STORE_X + i % 9 * 18, y + STORE_Y + i / 9 * 18, menu.available(menu.page()*PAGE_SLOTS+i));
        for (int i = 0; i < 27; i++)
            slotWell(g, x + STORE_X + i % 9 * 18, y + INV_Y + i / 9 * 18, true);
        for (int i = 0; i < 9; i++)
            slotWell(g, x + STORE_X + i * 18, y + HOTBAR_Y, true);
        if (menu.selecting()) for (int i=0;i<36;i++) if (menu.selected(i)) {
            int sx=x+STORE_X+i%9*18-1, sy=y+(i<9?HOTBAR_Y:INV_Y+(i/9-1)*18)-1;
            g.renderOutline(sx,sy,18,18,ConsolePalette.ACCENT);
        }
        if (inventory.selected >= 0 && inventory.selected < 9)
            g.renderOutline(x + STORE_X - 1 + inventory.selected * 18, y + HOTBAR_Y - 1, 18, 18, ConsolePalette.ACCENT);
    }

    private void channelHeader(GuiGraphics g, int y, boolean liquids) {
        int sender = liquids ? FLUID_OUT : ITEM_OUT;
        int stopped = liquids ? FLUID_STOP : ITEM_STOP;
        boolean confirmed = menu.has(CONNECTED);
        boolean paused = confirmed && menu.has(stopped);
        boolean ready = confirmed && menu.has(READY);
        int c = paused || (confirmed && !ready) ? ALERT : liquids ? BLUE : MINT;
        text(g, (liquids ? "流体" : "物品") + (paused ? "停" : ""), 187, y, 36, c);
        String flow = confirmed ? (menu.has(sender) ? "本端 → 对端" : "本端 ← 对端") : "未连接";
        right(g, flow, 293, y, 69, c);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        text(g, "虫洞 · 物流端点", 30, 10, 121, ConsolePalette.TEXT);
        right(g, "仅运介质 · 不传送玩家", 298, 10, 129, STEEL);
        boolean wait = menu.has(INTENT) || (menu.has(CONNECTED) && !menu.has(READY));
        int statusColor = wait ? ALERT : menu.has(CONNECTED) ? MINT : BLUE;
        g.fill(13, 28, 17, 32, statusColor);
        text(g, lineStatus(), 23, 26, 270, statusColor);

        text(g, "本端物品  " + menu.occupied() + " / " + menu.visibleSize() + " 格", 10, 41, 159, ConsolePalette.TEXT);
        text(g, "仓页 "+(menu.page()+1)+"/"+menu.pages()+" · 滚轮翻页",61,92,117,STEEL);
        channelHeader(g, 45, false);
        text(g,(menu.rate()==0?"未配对":menu.rate()+"件/20刻")+" · 实收 "+menu.lastItems(),185,56,111,MILD);
        channelHeader(g, 100, true);
        text(g, tankName(), 185, 112, 33, BLUE);
        right(g, menu.amount() + "/4000 mB", 295, 112, 76, TEXT);
        text(g, "1000/20刻", 185, 124, 52, MILD);
        right(g, "收 " + menu.lastFluid() + " mB", 295, 124, 54, MILD);
    }

    @Override public boolean mouseScrolled(double x,double y,double amount){
        int op=amount>0?PAGE_LEFT:PAGE_RIGHT;
        if(amount!=0&&x<leftPos+179&&y<topPos+INV_Y&&menu.suggests(op,hand())&&minecraft.gameMode!=null){
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId,op);
            return true;
        }
        return super.mouseScrolled(x,y,amount);
    }
    @Override protected void slotClicked(Slot slot,int id,int button,ClickType type) {
        if (menu.selecting()) {
            int i=menu.inventoryIndex(id);
            if (slot!=null && i>=0 && button==0 && type==ClickType.PICKUP && minecraft.gameMode!=null)
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,SLOT_SELECT+i);
            return;
        }
        super.slotClicked(slot,id,button,type);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        for (int i = 0; i < buttons.length; i++) {
            Button b = buttons[i];
            b.active = menu.suggests(i, hand());
            b.visible = i!=TIER_UP || menu.has(TIER_ENABLED) && (menu.visibleSize()==18 || menu.visibleSize()==27);
            if(i==PAGE_LEFT||i==PAGE_RIGHT)b.visible=menu.pages()>1;
            if(i==BULK_MODE)b.visible=menu.has(MAY_BULK);
            if(i==BULK_COMMIT)b.visible=menu.selecting();
            if(i==LINK)b.visible=!menu.has(CONNECTED)&&!menu.has(INTENT);
            if(i==UNLINK)b.visible=menu.has(CONNECTED)||menu.has(INTENT);
            ((DaylightButton)b).selected(b.active&&(i==LINK||i==BULK_COMMIT||i==DRAIN_TANK||i==FILL_TANK));
            String label = buttonText(i);
            if (!b.getMessage().getString().equals(label)) b.setMessage(Component.literal(label));
        }
        renderBackground(g);
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
    }
}
