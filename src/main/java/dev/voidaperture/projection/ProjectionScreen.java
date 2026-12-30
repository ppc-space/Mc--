package dev.voidaperture.projection;

import dev.voidaperture.ConsolePalette;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import static dev.voidaperture.projection.ProjectionMenu.*;

final class ProjectionScreen extends AbstractContainerScreen<ProjectionMenu> {
    private static final int W = 308, H = 228;
    private static final int PANEL = ConsolePalette.CARD, INK = ConsolePalette.EDGE, LIGHT = ConsolePalette.TEXT,
            METAL = ConsolePalette.HEADER, STEEL = ConsolePalette.MUTED, MID = ConsolePalette.LINE,
            SOFT = ConsolePalette.MUTED, BLUE = ConsolePalette.BLUE, MINT = ConsolePalette.CYAN, GOLD = ConsolePalette.ALERT;
    private static final int[] ACTIONS = {CLEAR, PRECHECK, ACTIVATE, EDIT_AGAIN, CLAIM, UNISOLATE};
    private static final String[] BUTTON_NAMES = {"取消选择", "检查布局", "确认投放", "退回编辑", "领取物品", "解除隔离"};
    private static final int[] AX = {8, 221, 221, 221, 221, 221};
    private static final int[] AY = {178, 51, 71, 91, 111, 131};
    private static final int[] AW = {118, 79, 79, 79, 79, 79};
    private static final String[] BUTTON_TIPS = {
        "仅取消当前虚拟蓝图的选择，不移除已落地的映像。",
        "服务器核对布局、真实占位、区块与权限；结果在聊天中显示。",
        "锁定当前布局并由服务器重新核验。只固化得到验证的功能。",
        "关闭已固化功能，保存映像布局，并把可追回的未消耗实物结算到待领账本。",
        "依背包可接收量领取真实余额；仅有经验时也可尝试领取。",
        "解除本机隔离；能否解除由服务器检查未结算条目和当前轮次。"
    };
    private static final String[] FILTERS = {"全部", "可固化", "可编辑", "仅蓝图"};
    private final Button[] operations = new Button[ACTIONS.length];
    private final Button[] rows = new Button[ProjectionPlan.Kind.values().length];
    private EditBox search;
    private Button filter, conditioner, eject;
    private int filterIndex;
    private int confirming = -1;
    private long confirmationExpires;

    ProjectionScreen(ProjectionMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Override protected void init() {
        super.init();
        String query = search == null ? "" : search.getValue();
        search = new EditBox(font, leftPos + 8, topPos + 43, 72, 17, Component.literal("检索投影目录"));
        search.setMaxLength(28);
        search.setHint(Component.literal("检索 · 回车选"));
        search.setValue(query);
        addRenderableWidget(search);
        filter = addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(FILTERS[filterIndex]), ignored -> {
            filterIndex = (filterIndex + 1) % FILTERS.length;
            confirming = -1;
        }).bounds(leftPos + 82, topPos + 43, 44, 17).build());
        filter.setTooltip(Tooltip.create(Component.literal("切换全部 / 可固化 / 可编辑 / 仅蓝图。只筛本版已开放的条目。")));

        var list = ProjectionPlan.Kind.values();
        for (int i = 0; i < list.length; i++) {
            final var kind = list[i];
            rows[i] = addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(kind.label + " · " + capability(kind)),
                    ignored -> act(kind.ordinal()))
                    .bounds(leftPos + 8, topPos + 62 + i * 14, 118, 13).build());
            rows[i].setTooltip(Tooltip.create(Component.literal(kind.label + "："
                    + (kind.runnable() ? "可编辑，可申请固化。" : kind.placeable() ? "可编辑；本版不可固化。" : "仅选择虚拟条目，不可摆放。")
                    + " 蓝图从不进入背包。")));
            rows[i].setTooltipDelay(260);
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            final int action = ACTIONS[i];
            operations[i] = addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal(BUTTON_NAMES[i]), ignored -> act(action==CLEAR && menu.receipt()?ASSEMBLE:action))
                    .bounds(leftPos + AX[i], topPos + AY[i], AW[i], 17).build());
            operations[i].setTooltip(Tooltip.create(Component.literal(BUTTON_TIPS[i])));
            operations[i].setTooltipDelay(260);
        }
        eject=addRenderableWidget(dev.voidaperture.DaylightButton.make(Component.literal("自动弹出"),ignored->act(EJECT))
            .bounds(leftPos+221,topPos+132,79,17).build());
        eject.setTooltip(Tooltip.create(Component.literal("切换方向。基片从本机弹出，铁锭从各固化熔炉弹出。")));
        conditioner = addRenderableWidget(dev.voidaperture.DaylightButton.make(
                Component.translatable(ConditionerMenu.KEY+"condition_title"),ignored->act(CONDITION))
                .bounds(leftPos+145,topPos+5,78,16).build());
        updateControls();
    }

    private static String capability(ProjectionPlan.Kind kind) {
        return kind.runnable() ? "固化" : kind.placeable() ? "编辑" : "蓝图";
    }

    private void act(int action) {
        if (!menu.suggests(action) || minecraft.gameMode == null) return;
        long now = Util.getMillis();
        if ((action == ACTIVATE || action == EDIT_AGAIN || action == ASSEMBLE) && (confirming != action || now >= confirmationExpires)) {
            confirming = action;
            confirmationExpires = now + 5000;
            return;
        }
        confirming = -1;
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override public boolean keyPressed(int key,int scan,int mods){
        if(search.isFocused()&&key!=256){
            if(key==257||key==335){
                int match=-1;
                for(int i=0;i<rows.length;i++)if(rows[i].visible&&rows[i].active){
                    if(match>=0)return true;
                    match=i;
                }
                if(match>=0)act(match);
            }else search.keyPressed(key,scan,mods);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    private boolean matches(ProjectionPlan.Kind k, String q) {
        boolean filterOK = switch (filterIndex) {
            case 1 -> k.runnable();
            case 2 -> k.placeable();
            case 3 -> !k.placeable();
            default -> true;
        };
        return filterOK && (q.isEmpty() || k.label.toLowerCase(Locale.ROOT).contains(q) ||
                k.name().toLowerCase(Locale.ROOT).contains(q));
    }

    private void updateControls() {
        eject.setMessage(Component.literal("自动弹出 · "+menu.outputFace()));
        eject.active=menu.suggests(EJECT);
        conditioner.visible = conditioner.active = menu.suggests(CONDITION);
        if (Util.getMillis() >= confirmationExpires) confirming = -1;
        var nextFilter = FILTERS[filterIndex];
        if (!filter.getMessage().getString().equals(nextFilter)) filter.setMessage(Component.literal(nextFilter));
        String q = search.getValue().strip().toLowerCase(Locale.ROOT);
        var list = ProjectionPlan.Kind.values();
        int i = 0;
        for (var k : list) {
            Button row = rows[k.ordinal()];
            row.visible = matches(k, q);
            ((dev.voidaperture.DaylightButton)row).selected(menu.selected()==k);
            row.active = row.visible && menu.suggests(k.ordinal());
            if (row.visible) row.setY(topPos + 62 + i++ * 14);
        }
        for (int a = 0; a < ACTIONS.length; a++) {
            Button b = operations[a];
            boolean assembly = ACTIONS[a]==CLEAR && menu.receipt();
            int action=assembly?ASSEMBLE:ACTIONS[a];
            b.active = menu.suggests(action);
            boolean editing=menu.mode()==ProjectionPlan.Mode.EDIT.ordinal();
            b.visible=switch(action){
                case PRECHECK,ACTIVATE -> editing;
                case EDIT_AGAIN -> !editing&&menu.mode()==ProjectionPlan.Mode.ACTIVE.ordinal();
                case UNISOLATE -> menu.isolated();
                default -> true;
            };
            ((dev.voidaperture.DaylightButton)b).selected(b.active&&(confirming==action||
                    confirming<0&&(action==ACTIVATE||action==CLAIM&&menu.stock()>0||action==ASSEMBLE)));
            if(action==EDIT_AGAIN)b.setY(topPos+51);
            if(action==CLAIM)b.setY(topPos+(editing?91:71));
            if(action==UNISOLATE)b.setY(topPos+(editing?111:91));
            String label = confirming == action ? "再次点击确认" : assembly?"装配拟似黑洞核心":BUTTON_NAMES[a];
            if(!assembly&&a==0&&!b.getMessage().getString().equals(label))b.setTooltip(Tooltip.create(Component.literal(BUTTON_TIPS[0])));
            if(assembly && !b.getMessage().getString().equals(label))
                b.setTooltip(Tooltip.create(Component.literal("本轮回执一次、6 同化组件、2 哭泣的黑曜石。"+
                    (dev.voidaperture.Industry.clientActive()?"另需 1 强化机架、4 相钨合金板和 2 引力线圈。":"")+"先领清库存与经验，背包留 1 空格。")));
            if (!b.getMessage().getString().equals(label)) b.setMessage(Component.literal(label));
        }
    }

    private static void pane(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, ConsolePalette.LINE);
        g.fill(x, y, x + w - 1, y + h - 1, MID);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, INK);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, PANEL);
    }

    private void text(GuiGraphics g, String value, int x, int y, int maxWidth, int color) {
        g.drawString(font, font.plainSubstrByWidth(value, maxWidth), x, y, color, false);
    }

    private void right(GuiGraphics g, String value, int x, int y, int maxWidth, int color) {
        var clipped = font.plainSubstrByWidth(value, maxWidth);
        text(g, clipped, x - font.width(clipped), y, maxWidth, color);
    }

    private String modeLine() {
        if (!menu.synced()) return "正在同步 · 操作未开放";
        if (menu.mode() == ProjectionPlan.Mode.SETTLE.ordinal())
            return menu.receipt() ? "领取余料与经验后，左下装配核心" : "待结清 · 不发放探索专属物";
        if (menu.mode() == ProjectionPlan.Mode.ACTIVE.ordinal()) return "固化运行 · 仅已验证功能接受真实投入";
        if(menu.selected()==null)return "选蓝图后右击放置，再回本机检查或直接投放";
        return "右击放置，左击移除整组。完成后回本机检查布局。";
    }

    private String issue() {
        if (!menu.synced()) return "同步中";
        if (menu.hasUnloadedWork()) return "布局区块未加载";
        if (menu.unsupported() > 0) return "不可固化 " + menu.unsupported() + " 组";
        if (menu.mode() == ProjectionPlan.Mode.EDIT.ordinal()) return "待检查";
        return menu.isolated() ? "外部接口已隔离" : "可领取";
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        g.fill(x + 3, y + 3, x + W + 3, y + H + 3, 0x75000000);
        g.fill(x, y, x + W, y + H, INK);
        g.fill(x + 2, y + 2, x + W - 2, y + H - 2, MID);
        g.fill(x + 2, y + 2, x + W - 4, y + H - 4, ConsolePalette.LINE);
        g.fill(x + 4, y + 4, x + W - 4, y + H - 4, METAL);
        g.fill(x + 9, y + 7, x + 22, y + 18, STEEL);
        g.fill(x + 12, y + 9, x + 19, y + 15, BLUE);
        g.fill(x + 14, y + 10, x + 17, y + 13, INK);
        pane(g, x + 8, y + 22, 292, 17);
        pane(g, x + 131, y + 52, 84, 124);
        pane(g, x + 221, y + 152, 79, 43);
        pane(g, x + 8, y + 198, 292, 23);
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        text(g, "基础物质投影仪", 28, 9, 118, ConsolePalette.TEXT);
        right(g, menu.synced() ? "布局 " + menu.displayRevision() : "同步中", 298, 9, 70, STEEL);
        int modeColor = menu.mode() == ProjectionPlan.Mode.ACTIVE.ordinal() ? MINT :
                menu.mode() == ProjectionPlan.Mode.SETTLE.ordinal() ? GOLD : BLUE;
        text(g, modeLine(), 14, 26, 241, modeColor);
        if (menu.isolated()) right(g, "隔离", 293, 26, 34, GOLD);

        String selected = menu.selected() == null ? "未选蓝图" : menu.selected().label + " × " + menu.quantity();
        text(g, selected, 10, 164, 114, STEEL);
        boolean any = false;
        for (Button row : rows) if (row.visible) any = true;
        if (!any) text(g, "未找到目录条目", 10, 71, 114, STEEL);

        text(g, "投影范围", 132, 42, 82, ConsolePalette.TEXT);
        text(g, "布局操作", 221, 42, 79, ConsolePalette.TEXT);
        for (int i = 0; i < 9; i++) {
            int x = 135 + i % 3 * 25, y = 57 + i / 3 * 15;
            boolean loaded = menu.loaded(i);
            if (i == 4) g.fill(x - 1, y - 1, x + 24, y + 14, BLUE);
            g.fill(x, y, x + 23, y + 13, loaded ? ConsolePalette.HIGHLIGHT : ConsolePalette.SLOT);
            String counts = menu.synced() ? loaded ? Integer.toString(menu.cellCount(i)) : "×" : "·";
            text(g, counts, x + 2, y + 2, 21, loaded ? LIGHT : GOLD);
        }
        if (menu.synced()) {
            text(g, "X " + menu.xMin(), 137, 106, 71, SOFT);
            text(g, "至 " + (menu.xMin() + 47), 137, 116, 71, LIGHT);
            text(g, "Z " + menu.zMin(), 137, 126, 71, SOFT);
            text(g, "至 " + (menu.zMin() + 47), 137, 136, 71, LIGHT);
            text(g, "Y " + menu.yMin(), 137, 146, 71, SOFT);
            text(g, "至 " + menu.yMax(), 137, 156, 71, LIGHT);
        }
        text(g, "数字为格数", 134, 180, 78, STEEL);
        text(g, "× 未加载", 134, 188, 78, STEEL);

        int issueColor = menu.unsupported() > 0 || menu.hasUnloadedWork() ? GOLD : SOFT;
        text(g, issue(), 226, 157, 69, issueColor);
        text(g, "待领物品", 226, 170, 69, LIGHT);
        text(g, menu.synced() ? menu.stock() + " 件" : "—", 226, 181, 69, MINT);

        int loadColor = menu.load() >= 192 ? GOLD : menu.load() >= 128 ? BLUE : MINT;
        String tail = confirming == ACTIVATE ? "再次点击：提交本轮固化" :
                confirming == EDIT_AGAIN ? "再次点击：关闭功能、结清并保留布局" :
                menu.load() >= 192 ? "临界连续 " + menu.streak() + " / 100 刻" :
                menu.load() >= 128 ? "预警 · 128 / 192" : "范围为 3×3 区块";
        text(g, "负载 " + menu.load() + "  ·  " + menu.size() + " 格", 15, 202, 123, loadColor);
        g.fill(15, 214, 13 + 125, 218, MID);
        if (menu.load() > 0) g.fill(15, 214, 15 + Math.min(123, 123 * Math.min(192, menu.load()) / 192), 218, loadColor);
        g.fill(96, 212, 97, 219, ConsolePalette.LINE);
        text(g, tail, 144, 207, 149, SOFT);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        updateControls();
        renderBackground(g);
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
    }
}
