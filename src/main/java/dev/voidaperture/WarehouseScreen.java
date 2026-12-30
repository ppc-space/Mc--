package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import static dev.voidaperture.WarehouseMenu.*;

/** Client-only control panel. All numbers and enabled states are derived from the server view. */
final class WarehouseScreen extends AbstractContainerScreen<WarehouseMenu> {
    private static final int EDGE = ConsolePalette.EDGE, PANEL = ConsolePalette.CARD, METAL = ConsolePalette.HEADER,
            STEEL = ConsolePalette.MUTED, BEVEL = ConsolePalette.LINE, TEXT = ConsolePalette.TEXT, ACCENT = ConsolePalette.ACCENT,
            MILD = ConsolePalette.MUTED, MINT = ConsolePalette.CYAN, BLUE = ConsolePalette.BLUE, ALERT = ConsolePalette.ALERT;
    private static final int[] STEPS = {FORMED, ANCHOR, PAIRED, BOUND};
    private static final String[] NAMES = {"成型", "挂锚", "配对", "绑定"};
    private static final String[] TIPS = {
        "核对货栈九格及朝向。未成型时按提示修补。",
        "将货栈绑定到背面锚的当前线路，不创建新配对。",
        "授权后，相邻设备可按端口方向存取货物。再次点击撤销授权。",
        "暂停或恢复这条线路。请先确认对端和货物方向。",
        "解除货栈绑定，不等于拆锚或解除两锚配对。",
        "只显示给你；退出界面可沿光点手搭，不会放出实体。",
        "材料齐全才启动；逐格消耗背包物品。遇到困难暂停，不覆盖。",
        "只停止本次施工。已建方块留下，已用材料不自动退回。"
    };
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(
            VoidAperture.ID, "textures/aperture/anchor_idle.png");
    private final Button[] controls = new Button[8];

    WarehouseScreen(WarehouseMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 296;
        imageHeight = 232;
    }

    @Override protected void init() {
        super.init();
        int[] offsets = {10, 65, 120, 185, 242, 10, 79, 148};
        int[] widths = {52, 52, 62, 54, 44, 66, 66, 66};
        for (int i = 0; i < controls.length; i++) {
            final int id = i;
            Button b = dev.voidaperture.DaylightButton.make(Component.literal(buttonLabel(i)), ignored -> {
                int op=id==1&&menu.suggests(FORM_BIND)?FORM_BIND:id;
                if (menu.suggests(op) && minecraft.gameMode != null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, op);
            }).bounds(leftPos + offsets[i], topPos + (id<5 ? 166 : 205), widths[i], 20).build();
            b.setTooltip(Tooltip.create(Component.literal(TIPS[i])));
            b.setTooltipDelay(350);
            b.active = menu.suggests(i);
            controls[i] = addRenderableWidget(b);
        }
        addRenderableWidget(dev.voidaperture.DaylightButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+215,topPos+205,70,18).build());
    }

    private int primary(){
        if(menu.suggests(FORM_BIND))return 1;
        return switch(menu.status()){
            case 0 -> 0;
            case 7 -> 1;
            case 8 -> 2;
            case 9 -> 3;
            default -> menu.printStatus()==BuildPrinter.Status.READY||menu.printStatus()==BuildPrinter.Status.PAUSED?6:-1;
        };
    }

    private String buttonLabel(int id) {
        return switch (id) {
            case 0 -> "检查成型";
            case 1 -> menu.suggests(FORM_BIND)?"成型并绑定":"绑定线路";
            case 2 -> menu.has(AUTO) ? "撤销自动化" : "启用自动化";
            case 3 -> menu.has(PAUSED) ? "恢复线路" : "暂停线路";
            case 4 -> "解绑";
            case 5 -> menu.previewShown() ? "收起投影" : "投影预览";
            case 6 -> menu.printStatus()==BuildPrinter.Status.RUNNING ? "暂停施工" :
                    menu.printStatus()==BuildPrinter.Status.PAUSED ? "继续施工" : "逐格打印";
            default -> "取消施工";
        };
    }

    private String hint() {
        return switch (menu.status()) {
            case 0 -> menu.suggests(FORM_BIND)?"已配对。核对方向后可直接成型并绑定，自动化另行开启。":"按下「检查成型」，核对 3 × 2 × 2 范围内的九格。";
            case 1 -> "补齐上方标记的缺件，再检查成型。";
            case 2 -> "等待标记区块加载，再检查成型。";
            case 3 -> "核对标记处的方块、朝向和占用情况。";
            case 4 -> "在上层后排中间框架的背面挂上锚点。";
            case 5 -> "背面锚不属于你，无法绑定或读取库存。";
            case 6 -> "先在两端锚的菜单点「配对」：发送端在先。";
            case 7 -> "核对上方方向和对端坐标，再点「绑定线路」。";
            case 8 -> "已绑定。确认允许相邻设备存取后，启用自动化。";
            case 9 -> "线路暂停中。准备好后恢复线路。";
            case 10 -> "检查对端锚和区块；货栈不会强制加载。";
            case 11 -> "请先取出收货端积压的物品。";
            case 12 -> "本机发送：从左前进货口接入。";
            case 13 -> "本机接收：从右前或右下抽取同一份库存。";
            case 14 -> "锚点数据已锁定，请检查存档。";
            case 15 -> menu.has(BOUND) ? "线路有变，先解绑，再核对新线路。" : "线路有变，核对对端后重新绑定。";
            default -> "正在同步货栈状态…";
        };
    }

    private String location() {
        if (!menu.synced()) return "正在读取结构…";
        if (menu.status() >= 1 && menu.status() <= 3) return "检查位置   " + menu.coordinates();
        if (menu.has(PAIRED))
            return (menu.has(SOURCE) ? "本机 → 对端   " : "本机 ← 对端   ") + menu.coordinates();
        return "底层  I C O / F F F     上层  F · F / · M ·";
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x + 3, y + 4, x + 299, y + 236, 0x77000000);
        g.fill(x, y, x + 296, y + 232, EDGE);
        g.fill(x + 2, y + 2, x + 294, y + 230, BEVEL);
        g.fill(x + 2, y + 2, x + 292, y + 228, ConsolePalette.LINE);
        g.fill(x + 4, y + 4, x + 292, y + 228, METAL);
        g.fill(x + 1, y + 17, x + 4, y + 23, ACCENT);
        g.fill(x + 292, y + 17, x + 295, y + 23, ACCENT);
        g.blit(ICON, x + 9, y + 6, 0, 0, 16, 16, 16, 16);
        inset(g, x + 9, y + 26, 278, 48);
        inset(g, x + 9, y + 109, 278, 52);
    }

    private static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, ConsolePalette.LINE);
        g.fill(x, y, x + w - 1, y + h - 1, STEEL);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, EDGE);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }

    private void text(GuiGraphics g, String value, int x, int y, int maxWidth, int color) {
        g.drawString(font, font.plainSubstrByWidth(value, maxWidth), x, y, color, false);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        int state = menu.status();
        boolean warning = state == 1 || state == 2 || state == 3 || state == 5 ||
                state == 10 || state == 11 || state == 14 || state == 15;
        int ink = warning ? ALERT : state == 12 || state == 13 ? MINT : BLUE;
        text(g, "折距货栈", 30, 10, 53, ConsolePalette.TEXT);
        String facing = switch (menu.facing()) {
            case 2 -> "北"; case 3 -> "南"; case 4 -> "西"; case 5 -> "东"; default -> "-";
        };
        if (menu.synced()) text(g, "正面朝" + facing, 89, 10, 55, STEEL);
        String badge = label(state);
        int bx = 277 - Math.min(font.width(badge), 114);
        g.fill(bx - 13, 7, 286, 22, PANEL);
        g.fill(bx - 8, 12, bx - 4, 16, ink);
        text(g, badge, bx, 10, 114, ink);

        for (int i = 0; i < STEPS.length; i++) {
            int x = 19 + 68 * i;
            boolean done = menu.has(STEPS[i]);
            int c = done ? MINT : MILD;
            g.fill(x, 37, x + 8, 45, c);
            g.fill(x + 1, 38, x + 7, 44, PANEL);
            if (done) g.fill(x + 2, 39, x + 6, 43, c);
            text(g, NAMES[i], x + 12, 36, 37, c);
            if (i < 3) g.fill(x + 42, 40, x + 60, 41, menu.has(STEPS[i + 1]) ? MINT : BEVEL);
        }
        text(g, location(), 18, 55, 260, warning ? ALERT : TEXT);

        boolean inventory = menu.synced() && menu.has(ANCHOR);
        int used = inventory ? menu.used() : 0;
        text(g, inventory ? "本端  " + used + "/9 格  " + menu.count() + " 件" : "本端库存  -", 12, 80, 118, ConsolePalette.TEXT);
        for (int i = 0; i < 9; i++) {
            int x = 12 + i * 12;
            g.fill(x, 95, x + 10, 102, STEEL);
            g.fill(x + 1, 96, x + 9, 101, i < used ? MINT : BEVEL);
        }
        g.fill(130, 80, 131, 103, BEVEL);
        text(g, "全线共享  8 件 / 20 有效刻", 141, 80, 144, ConsolePalette.TEXT);
        text(g, "最近一笔  " + (menu.last() > 0 ? menu.last() + " 件" : "暂无"), 141, 94, 144, STEEL);
        text(g, hint(), 17, 116, 260, warning ? ALERT : TEXT);
        text(g, "手动存取或配对：空手右击背面锚。", 17, 131, 260, MILD);
        text(g, "I 左前进货  /  O 右前与底面共用库存", 17, 146, 260, MINT);
        if (menu.printStatus()!=BuildPrinter.Status.OFF) {
            String stage = switch (menu.printStatus()) {
                case READY -> "可施工";
                case RUNNING -> "施工中";
                case PAUSED -> "暂停";
                case DONE -> "齐备";
                case FROZEN -> "待人工核账";
                case BLOCKED -> "有阻挡";
                case NOT_LOADED -> "未加载";
                case NEED_MATERIALS -> "缺材料";
                case DENIED -> "无权限";
                case BUSY -> "其他施工中";
                default -> "未启用";
            };
            text(g,stage+"  框架 "+menu.framesMissing()+"/背包"+menu.framesHeld()+
                    "  端口 "+menu.portsMissing()+"/背包"+menu.portsHeld(),12,192,272,ConsolePalette.TEXT);
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        for (int i = 0; i < controls.length; i++) {
            Button b = controls[i];
            b.visible = i < 5 || menu.printStatus()!=BuildPrinter.Status.OFF;
            b.active = menu.suggests(i)||i==1&&menu.suggests(FORM_BIND);
            if(i==1||i==4)b.visible=b.active;
            if(i==2||i==3)b.visible=menu.has(BOUND);
            ((DaylightButton)b).selected(i==primary());
            String label = buttonLabel(i);
            if (!b.getMessage().getString().equals(label)) b.setMessage(Component.literal(label));
        }
        renderBackground(g);
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
    }
}
