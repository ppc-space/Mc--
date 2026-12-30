package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

import static dev.voidaperture.RelayMenu.*;

final class RelayScreen extends AbstractContainerScreen<RelayMenu> {
    private static final int W = 308, H = 226;
    private static final int EDGE = ConsolePalette.EDGE, PANEL = ConsolePalette.CARD, METAL = ConsolePalette.HEADER,
            BEVEL = ConsolePalette.LINE, TEXT = ConsolePalette.TEXT, STEEL = ConsolePalette.MUTED, SOFT = ConsolePalette.MUTED,
            ACCENT = ConsolePalette.ACCENT, MINT = ConsolePalette.CYAN, BLUE = ConsolePalette.BLUE, ALERT = ConsolePalette.ALERT;
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(
            VoidAperture.ID, "textures/aperture/anchor_idle.png");
    private static final int[] BX = {9, 68, 127, 13, 160, 186, 80, 227, 13, 160};
    private static final int[] BY = {200, 200, 200, 123, 123, 200, 123, 123, 144, 144};
    private static final int[] BW = {56, 56, 56, 63, 63, 56, 65, 65, 132, 132};
    private static final String[] TIPS = {
            "检查 3 × 3 × 2 内的 15 格、朝向和占用。",
            "绑定到中层后排中央 M 面的虫洞及其已确认路线。",
            "授权相邻设备按外侧端口存取。两端中继都必须各自审核授权。",
            "左外口依次切物品、流体、关闭。先撤销本机授权、清空受影响缓存。切换会清过滤及主动推送设置。",
            "右外口依次切物品、流体、关闭。先撤销本机授权、清空受影响缓存。切换会清过滤及主动推送设置。",
            "解绑本机中继，不拆虫洞，也不清空虫洞库存。",
            "按左口当前介质读取副手代表物。空副手清除过滤。先撤销本机授权。",
            "按右口当前介质读取副手代表物。空副手清除过滤。先撤销本机授权。",
            "物品出口可切换主动推送。先撤权，在外侧相邻位置放原版单木桶。",
            "物品出口可切换主动推送。先撤权，在外侧相邻位置放原版单木桶。"
    };
    private PrinterPanelWidgets printing;
    private final Button[] controls = new Button[10];

    RelayScreen(RelayMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Override protected void init() {
        super.init();
        for (int i = 0; i < controls.length; i++) {
            int action = i;
            Button b = dev.voidaperture.DaylightButton.make(Component.literal(label(i)), ignored -> {
                int op=action==BIND&&menu.suggests(FORM_BIND)?FORM_BIND:action;
                if (menu.suggests(op) && minecraft.gameMode != null)
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, op);
            }).bounds(leftPos + BX[i], topPos + BY[i], BW[i], 18).build();
            b.setTooltip(Tooltip.create(Component.literal(TIPS[i])));
            b.setTooltipDelay(250);
            b.active = menu.suggests(i);
            controls[i] = addRenderableWidget(b);
        }
        printing = new PrinterPanelWidgets(menu.printer(), 3,
                action -> { if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action); },
                b -> addRenderableWidget(b), leftPos+112, topPos+4, leftPos+13, topPos+123, 282);
        addRenderableWidget(dev.voidaperture.DaylightButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+245,topPos+200,54,18).build());
    }

    private String label(int button) {
        return switch (button) {
            case CHECK -> "检查成型";
            case BIND -> menu.suggests(FORM_BIND)?"成型并绑定":"绑定虫洞";
            case AUTHORIZE -> menu.has(AUTO) ? "关闭自动化" : "启动自动化";
            case CYCLE_LEFT, CYCLE_RIGHT -> "切换介质";
            case UNBIND -> "解绑中继";
            case SET_LEFT, SET_RIGHT -> "副手过滤";
            case ACTIVE_LEFT, ACTIVE_RIGHT ->
                menu.has(button == ACTIVE_LEFT ? PUSH_LEFT : PUSH_RIGHT) ? "改为被动抽取" : "主动推送木桶";
            default -> "";
        };
    }

    private String role(int i) {
        return switch (i) {
            case ITEMS_IN -> "物品入口";
            case ITEMS_OUT -> "物品出口";
            case FLUID_IN -> "流体入口";
            case FLUID_OUT -> "流体出口";
            default -> "端口关闭";
        };
    }

    private String status() {
        return switch (menu.status()) {
            case 0 -> "待成型";
            case 1 -> "缺件或方向不符";
            case 2 -> "区块未加载";
            case 3 -> "结构冲突";
            case 4 -> "背面缺虫洞";
            case 5 -> "锚点无效";
            case 6 -> "尚未配对";
            case 7 -> "待绑定";
            case 8 -> "未授权自动化";
            case 9 -> "等待对端中继";
            case 10 -> "对端未就绪";
            case 11 -> "两路暂停";
            case 12 -> "连线可运行";
            case 13 -> "两端端口不匹配";
            case 14 -> "权限失效";
            case 15 -> "物品出口受阻";
            case 16 -> "流体出口受阻";
            default -> "同步中";
        };
    }

    private String nextStep() {
        return switch (menu.status()) {
            case 0 -> menu.suggests(FORM_BIND)?"虫洞已配对，可直接成型并绑定。核对端口后再启动自动化。":"检查 15 格成型；左、右只与对端同侧对接。";
            case 1, 2, 3 -> "检查位置  " + menu.coordinates();
            case 4 -> "在中层后排中央框架的背面挂上升级后的虫洞。";
            case 5 -> "请确认虫洞有效，区块已加载。";
            case 6 -> "先用背面虫洞登记配对，本机不强制加载对端。";
            case 7 -> "在虫洞端连接确认后，把本机绑定到这条线路。";
            case 8 -> "配置外侧口和过滤；确认后授权相邻设备。";
            case 9 -> "对端也要绑定相同线路并授权中继，库存未复制。";
            case 10 -> "等待已有对端区块和线路；不强制加载。";
            case 11 -> "物品、流体独立暂停；在背面虫洞恢复需要的一路。";
            case 12 -> "方向由背面虫洞控制；物品与流体不共用额度。";
            case 13 -> "分别核对左右同侧；入口与出口必须介质相同。";
            case 14 -> "请靠近机器并重新打开控制界面。";
            case 15 -> "检查出口容器及可接受物品；没接到的不会扣走。";
            case 16 -> "检查接收罐余量及液种；不同流体不混入。";
            default -> "等待服务器同步…";
        };
    }

    private static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, ConsolePalette.LINE);
        g.fill(x, y, x + w - 1, y + h - 1, BEVEL);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, EDGE);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }

    private void text(GuiGraphics g, String value, int x, int y, int width, int color) {
        g.drawString(font, font.plainSubstrByWidth(value, width), x, y, color, false);
    }

    private void right(GuiGraphics g, String value, int x, int y, int width, int color) {
        String s = font.plainSubstrByWidth(value, width);
        text(g, s, x - font.width(s), y, width, color);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x + 3, y + 4, x + W + 3, y + H + 4, 0x77000000);
        g.fill(x, y, x + W, y + H, EDGE);
        g.fill(x + 2, y + 2, x + W - 2, y + H - 2, BEVEL);
        g.fill(x + 2, y + 2, x + W - 4, y + H - 4, ConsolePalette.LINE);
        g.fill(x + 4, y + 4, x + W - 4, y + H - 4, METAL);
        g.fill(x + 1, y + 17, x + 4, y + 23, ACCENT);
        g.fill(x + W - 4, y + 17, x + W - 1, y + 23, ACCENT);
        g.blit(ICON, x + 9, y + 6, 0, 0, 16, 16, 16, 16);
        inset(g, x + 8, y + 24, 292, 17);
        if (printing.showing()) { inset(g, x+8,y+65,290,106); return; }
        inset(g, x + 8, y + 46, 143, 121);
        inset(g, x + 155, y + 46, 143, 121);
        inset(g, x + 8, y + 171, 290, 24);
    }

    private void drawPort(GuiGraphics g, int x, boolean rightPort) {
        int role = menu.role(rightPort);
        boolean fluid = role == FLUID_IN || role == FLUID_OUT;
        boolean source = role == ITEMS_IN || role == FLUID_IN;
        boolean stop = role != OFF && menu.has(fluid ? FLUID_STOP : ITEM_STOP);
        boolean filter = menu.has(rightPort ? FILTER_RIGHT : FILTER_LEFT);
        boolean push = menu.has(rightPort ? PUSH_RIGHT : PUSH_LEFT);
        int c = stop ? ALERT : role == OFF ? SOFT : fluid ? BLUE : MINT;
        text(g, rightPort ? "右外侧口" : "左外侧口", x + 6, 54, 58, TEXT);
        right(g, role(role), x + 134, 54, 65, c);
        g.fill(x + 7, 66, x + 135, 67, BEVEL);
        String direction = role == OFF ? "无路线" : source ? "本端 → 同侧对端" : "本端 ← 同侧对端";
        text(g, direction, x + 7, 73, 125, c);
        text(g, "过滤  " + (filter ? "已设" : "未设"), x + 7, 88, 66, SOFT);
        if (stop) right(g, "已暂停", x + 135, 88, 46, ALERT);
        String mechanism = role == OFF ? "授权后按端口设置存取" : role == ITEMS_OUT
                ? (push ? "输出 · 主动推送相邻木桶" : "输出 · 相邻设备抽取")
                : role == FLUID_OUT ? "输出 · 相邻设备抽取" : "输入 · 相邻设备送入";
        text(g, mechanism, x + 7, 103, 128, TEXT);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        text(g, "界流中继阵", 29, 10, 83, ConsolePalette.TEXT);
        String facing = switch (menu.facing()) { case 2 -> "北"; case 3 -> "南"; case 4 -> "西"; case 5 -> "东"; default -> "—"; };
        if (menu.synced() && !menu.printer().available()) text(g, "正面朝" + facing, 106, 10, 64, STEEL);
        if (printing.draw(g,font,16,73,276,TEXT,SOFT)) return;
        int c = menu.status() == 12 ? MINT : menu.status() >= 0 && menu.status() != 0 ? ALERT : BLUE;
        String title = status();
        int width = Math.min(font.width(title), 101);
        g.fill(291 - width - 14, 8, 299, 21, PANEL);
        g.fill(291 - width - 9, 12, 291 - width - 5, 16, c);
        right(g, title, 291, 10, 101, c);
        text(g, nextStep(), 14, 28, 280, c);
        drawPort(g, 8, false);
        drawPort(g, 155, true);
        if (menu.has(OWNER_ANCHOR)) {
            text(g, "本端共享  " + menu.count() + " 件  /  " + menu.amount() + " mB", 14, 175, 172, TEXT);
            right(g, "余" + menu.free() + "格 / " + Math.max(0, 4000 - menu.amount()) + " mB", 292, 175, 102, SOFT);
            text(g, "20刻上限 8件 / 1000 mB", 14, 185, 149, SOFT);
            right(g, "实收 " + menu.lastItems() + "件 / " + menu.lastFluid() + " mB", 292, 185, 125, MINT);
        } else {
            text(g, "库存归背面虫洞，本机无另一份库存。", 14, 175, 279, SOFT);
            text(g, "外侧即接口；上、下、内侧与前后面不承接物流。", 14, 185, 279, TEXT);
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        printing.sync();
        for (int i = 0; i < controls.length; i++) {
            Button b = controls[i];
            b.visible = !printing.showing();
            if(i==BIND)b.visible&=!menu.has(BOUND);
            if(i>=AUTHORIZE)b.visible&=menu.has(BOUND);
            if(i==ACTIVE_LEFT||i==ACTIVE_RIGHT)b.visible&=menu.role(i==ACTIVE_RIGHT)==ITEMS_OUT;
            b.active = b.visible && (menu.suggests(i)||i==BIND&&menu.suggests(FORM_BIND));
            int next=menu.suggests(FORM_BIND)||menu.status()==7?BIND:menu.status()==0?CHECK:menu.status()==8?AUTHORIZE:-1;
            ((DaylightButton)b).selected(i==next&&b.active);
            String label = label(i);
            if (!b.getMessage().getString().equals(label)) b.setMessage(Component.literal(label));
        }
        renderBackground(g);
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
    }
}
