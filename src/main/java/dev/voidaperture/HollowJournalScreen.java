package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

import static dev.voidaperture.ConsolePalette.ALERT;
import static dev.voidaperture.ConsolePalette.CARD;
import static dev.voidaperture.ConsolePalette.CYAN;
import static dev.voidaperture.ConsolePalette.EDGE;
import static dev.voidaperture.ConsolePalette.HEADER;
import static dev.voidaperture.ConsolePalette.LINE;
import static dev.voidaperture.ConsolePalette.MUTED;
import static dev.voidaperture.ConsolePalette.PANEL;
import static dev.voidaperture.ConsolePalette.SLOT;
import static dev.voidaperture.ConsolePalette.TEXT;
import static dev.voidaperture.ConsolePalette.VIOLET;

final class HollowJournalScreen extends AbstractContainerScreen<HollowJournal> {
    private static final String[] ARCHIVES = {"resonance", "annealing", "navigation"};
    private static final int INNER = 10;
    private static final int READING_X = 106, READING_Y = 84, READING_END = 198;
    private static final int READING_WIDTH = 176, LINE_HEIGHT = 10;
    private static final int VISIBLE_LINES = (READING_END - READING_Y) / LINE_HEIGHT;
    private enum Page { HANDBOOK, PROGRESS, DIMENSION }

    private final DaylightButton[] tabs = new DaylightButton[Page.values().length];
    private final List<DaylightButton> sections = new ArrayList<>();
    private final List<DaylightButton> articleIndex = new ArrayList<>();
    private DaylightButton previous, next, indexToggle;
    private Page page = Page.HANDBOOK;
    private int section, article, firstLine;
    private boolean showingIndex;
    private List<FormattedCharSequence> lines = List.of();
    private final ItemStack icon = new ItemStack(HollowJournal.ITEM.get());

    HollowJournalScreen(HollowJournal menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 304;
        imageHeight = 226;
    }

    @Override
    protected void init() {
        super.init();
        tabs[0] = button(HollowHandbook.text("tab"), 10, 32, 76, 20, () -> select(Page.HANDBOOK));
        tabs[1] = button(tr("progress"), 91, 32, 76, 20, () -> select(Page.PROGRESS));
        tabs[2] = button(tr("dimension"), 172, 32, 76, 20, () -> select(Page.DIMENSION));
        button(tr("close"), 253, 32, 41, 20, this::onClose);

        sections.clear();
        int row = 0;
        for (var value : HollowHandbook.SECTIONS) {
            int selected = row;
            sections.add(button(HollowHandbook.text("section." + value.key()),
                    10, 60 + 19 * row++, 81, 17, () -> chooseSection(selected)));
        }
        previous = button(HollowHandbook.text("previous"), 106, 202, 51, 17, () -> chooseArticle(article - 1));
        next = button(HollowHandbook.text("next"), 234, 202, 51, 17, () -> chooseArticle(article + 1));
        indexToggle = button(HollowHandbook.text("index"), 244, 63, 41, 16, this::toggleIndex);

        articleIndex.clear();
        int longest = HollowHandbook.SECTIONS.stream().mapToInt(group -> group.articles().size()).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            int selected = i;
            articleIndex.add(button(Component.empty(), 106, 84 + 16 * i, 179, 15,
                    () -> chooseArticle(selected)));
        }

        prepareArticle();
        refreshControls();
    }

    private DaylightButton button(Component label, int x, int y, int width, int height, Runnable run) {
        return (DaylightButton) addRenderableWidget(DaylightButton.make(label, ignored -> run.run())
                .bounds(leftPos + x, topPos + y, width, height).build());
    }

    private List<HollowHandbook.Article> articles() {
        return HollowHandbook.SECTIONS.get(section).articles();
    }

    private void select(Page page) {
        this.page = page;
        refreshControls();
    }

    private void chooseSection(int value) {
        section = value;
        article = 0;
        showingIndex = false;
        firstLine = 0;
        prepareArticle();
        refreshControls();
    }

    private void chooseArticle(int value) {
        if (value < 0 || value >= articles().size()) return;
        article = value;
        showingIndex = false;
        firstLine = 0;
        prepareArticle();
        refreshControls();
    }

    private void toggleIndex() {
        showingIndex = !showingIndex;
        refreshControls();
    }

    private void prepareArticle() {
        var wrapped = new ArrayList<FormattedCharSequence>();
        for (var paragraph : articles().get(article).paragraphs()) {
            if (!wrapped.isEmpty()) wrapped.add(FormattedCharSequence.EMPTY);
            wrapped.addAll(font.split(paragraph, READING_WIDTH));
        }
        lines = List.copyOf(wrapped);
        firstLine = Math.min(firstLine, maxScroll());
    }

    private int maxScroll() {
        return Math.max(0, lines.size() - VISIBLE_LINES);
    }

    private void refreshControls() {
        boolean handbook = page == Page.HANDBOOK;
        for (int i = 0; i < tabs.length; i++) tabs[i].selected(page.ordinal() == i);
        for (int i = 0; i < sections.size(); i++) {
            var button = sections.get(i);
            button.visible = handbook;
            button.selected(section == i);
        }
        indexToggle.visible = handbook;
        indexToggle.setMessage(HollowHandbook.text(showingIndex ? "read" : "index"));
        previous.visible = handbook && !showingIndex;
        next.visible = previous.visible;
        previous.active = article > 0;
        next.active = article + 1 < articles().size();
        for (int i = 0; i < articleIndex.size(); i++) {
            var button = articleIndex.get(i);
            button.visible = handbook && showingIndex && i < articles().size();
            if (button.visible) {
                button.setMessage(articles().get(i).title());
                button.selected(article == i);
            }
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double amount) {
        if (page == Page.HANDBOOK && !showingIndex && amount != 0
                && x >= leftPos + READING_X && x < leftPos + 293
                && y >= topPos + READING_Y && y < topPos + READING_END) {
            firstLine = Mth.clamp(firstLine + (amount > 0 ? -3 : 3), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, amount);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        if (page == Page.PROGRESS && mouseX >= leftPos + 18 && mouseX < leftPos + 141) {
            int row = mouseY - topPos - 79;
            if (row >= 0 && row < 45) {
                String archive = "archive." + ARCHIVES[row / 15];
                graphics.renderComponentTooltip(font,
                        List.of(tr(archive + ".site"), tr(archive + ".repair")), mouseX, mouseY);
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, EDGE);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, PANEL);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + 26, HEADER);
        g.fill(x + 1, y + 26, x + imageWidth - 1, y + 27, LINE);
        g.fill(x + 1, y + 2, x + 3, y + 26, CYAN);
        g.renderItem(icon, x + INNER, y + 5);
        if (page == Page.HANDBOOK) {
            g.fill(x + 97, y + 60, x + 294, y + (showingIndex ? 220 : 198), CARD);
            g.fill(x + 97, y + 80, x + 294, y + 81, LINE);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        draw(g, title, 31, 10, 164, TEXT);
        var id = menu.snapshot.dimension();
        var dim = Component.translatableWithFallback(
                "dimension." + id.getNamespace() + "." + id.getPath().replace('/', '.'), id.toString());
        var player = minecraft.player;
        var erosion = menu.snapshot.inHollow() ? ErosionSync.current() : null;
        boolean urgent = player != null && erosion != null && erosion.seconds() <= 90
                && !erosion.protectedAt(player.position());
        if (urgent) {
            right(g, HollowHandbook.text("danger", ErosionOverlay.clock(erosion.seconds())),
                    294, 10, 104, ALERT);
        } else {
            right(g, dim, 294, 10, 104, CYAN);
        }
        switch (page) {
            case HANDBOOK -> drawHandbook(g);
            case PROGRESS -> drawProgress(g);
            case DIMENSION -> drawDimension(g);
        }
    }

    private void drawHandbook(GuiGraphics g) {
        var title = showingIndex ? HollowHandbook.text("section." + HollowHandbook.SECTIONS.get(section).key())
                : articles().get(article).title();
        draw(g, title, READING_X, 68, 132, CYAN);
        if (showingIndex) return;

        int end = Math.min(lines.size(), firstLine + VISIBLE_LINES);
        for (int i = firstLine; i < end; i++) {
            g.drawString(font, lines.get(i), READING_X, READING_Y + (i - firstLine) * LINE_HEIGHT, TEXT, false);
        }
        int max = maxScroll();
        if (max > 0) {
            int track = READING_END - READING_Y - 4;
            int thumb = Math.max(8, track * VISIBLE_LINES / lines.size());
            int position = firstLine * (track - thumb) / max;
            g.fill(288, READING_Y, 290, READING_Y + track, SLOT);
            g.fill(288, READING_Y + position, 290, READING_Y + position + thumb, CYAN);
        }
        g.drawCenteredString(font, HollowHandbook.text("page_count", article + 1, articles().size()), 196, 207, MUTED);
    }

    private void drawProgress(GuiGraphics g) {
        var data = menu.snapshot;
        int count = Integer.bitCount(data.archives());
        card(g, 10, 60, 138, 91, tr("archive_total", count));
        for (int i = 0; i < ARCHIVES.length; i++) {
            boolean learned = (data.archives() & (1 << i)) != 0;
            g.fill(19, 84 + i * 15, 22, 87 + i * 15, learned ? CYAN : LINE);
            draw(g, tr("archive." + ARCHIVES[i]), 27, 82 + i * 15, 70, TEXT);
            right(g, tr(learned ? "recorded" : "missing"), 139, 82 + i * 15, 45, learned ? CYAN : MUTED);
        }
        card(g, 156, 60, 138, 91, tr("expeditions"));
        row(g, 165, 285, 82, tr("first_relic"), tr(data.foundRelic() ? "claimed" : "unclaimed"),
                data.foundRelic() ? CYAN : MUTED);
        row(g, 165, 285, 97, tr("vaults"), tr("rounds", data.vaultRounds()), TEXT);
        row(g, 165, 285, 112, tr("outposts"), tr("rounds", data.outpostRounds()), TEXT);
        row(g, 165, 285, 127, tr("sights"), tr("sights_value", data.collections(), data.sights()), VIOLET);
        g.fill(10, 158, 294, 184, SLOT);
        draw(g, tr("next"), 18, 167, 55, CYAN);
        var eye = data.inHollow() ? EyeSync.current() : null;
        String hint = !data.inHollow() ? "enter" : !data.foundRelic() ? "find_relic"
                : count < ARCHIVES.length ? "find_archives"
                : eye != null && eye.phase() == 3 ? "eye_complete" : "visit_eye";
        draw(g, tr("hint." + hint), 76, 167, 209, TEXT);
    }

    private void drawDimension(GuiGraphics g) {
        var data = menu.snapshot;
        var player = minecraft.player;
        var pos = player == null ? null : player.blockPosition();
        card(g, 10, 60, 284, 47, tr("location"));
        draw(g, data.inHollow() ? Component.literal(data.region()) : tr("outside"), 19, 83, 117, TEXT);
        if (pos != null) right(g, tr("coords", pos.getX(), pos.getY(), pos.getZ()), 285, 83, 144, MUTED);

        card(g, 10, 114, 138, 70, tr("erosion"));
        card(g, 156, 114, 138, 70, tr("return"));
        if (!data.inHollow()) {
            draw(g, tr("unavailable"), 19, 140, 119, MUTED);
            draw(g, tr("hint.enter"), 165, 140, 119, MUTED);
            return;
        }
        drawErosion(g);
        if (data.hasReturn() && player != null) {
            var target = data.returnAt();
            double distance = Math.sqrt(target.distToCenterSqr(player.position()));
            draw(g, tr("monument", Math.round(distance)), 165, 138, 119, TEXT);
            draw(g, tr("coords", target.getX(), target.getY(), target.getZ()), 165, 153, 119, MUTED);
            draw(g, tr("return_use"), 165, 168, 119, CYAN);
        } else {
            draw(g, tr("no_return"), 165, 140, 119, MUTED);
        }
    }

    private void drawErosion(GuiGraphics g) {
        var player = minecraft.player;
        if (player != null && (player.isCreative() || player.isSpectator())) {
            draw(g, tr("immune"), 19, 140, 119, CYAN);
            return;
        }
        var state = ErosionSync.current();
        if (state == null || player == null) {
            draw(g, tr("waiting"), 19, 140, 119, MUTED);
            return;
        }
        boolean paused = state.protectedAt(player.position());
        int color = paused ? CYAN : state.seconds() <= 90 ? ALERT : TEXT;
        draw(g, tr(paused ? "paused" : "exposed"), 19, 137, 69, color);
        right(g, Component.literal(ErosionOverlay.clock(state.seconds())), 139, 137, 54, color);
        g.fill(19, 149, 139, 152, SLOT);
        g.fill(19, 149, 19 + Math.round(120 * Mth.clamp(state.seconds() / 480f, 0, 1)), 152, color);
        String field = switch (state.kind()) {
            case 1 -> "anchor";
            case 2 -> "black_hole";
            case 3 -> "stabilizer";
            case 4 -> "tide";
            case 5 -> "eye";
            case 6 -> "city";
            default -> "none";
        };
        draw(g, tr("field." + (paused ? field : "none")), 19, 157, 119, MUTED);
        var eye = EyeSync.current();
        if (eye != null && (eye.phase() == 1 || eye.phase() == 2)) {
            var text = eye.phase() == 1
                    ? tr("eye_calibration", Integer.bitCount(eye.mask()), ErosionOverlay.clock(eye.seconds()))
                    : tr("eye_resonance", ErosionOverlay.clock(eye.seconds()));
            draw(g, text, 19, 171, 119, VIOLET);
        } else if (paused && state.reserve() > 0) {
            draw(g, tr("reserve", ErosionOverlay.clock(state.reserve())), 19, 171, 119, MUTED);
        } else if (paused && state.radius() > 0) {
            draw(g, tr("radius", state.radius()), 19, 171, 119, MUTED);
        }
    }

    private void card(GuiGraphics g, int x, int y, int width, int height, Component label) {
        g.fill(x, y, x + width, y + height, CARD);
        g.fill(x, y + 16, x + width, y + 17, LINE);
        draw(g, label, x + 9, y + 5, width - 18, CYAN);
    }

    private void row(GuiGraphics g, int x, int end, int y, Component label, Component value, int color) {
        draw(g, label, x, y, 62, MUTED);
        right(g, value, end, y, 59, color);
    }

    private void draw(GuiGraphics g, Component label, int x, int y, int width, int color) {
        g.drawString(font, font.plainSubstrByWidth(label.getString(), width), x, y, color, false);
    }

    private void right(GuiGraphics g, Component label, int x, int y, int width, int color) {
        var value = font.plainSubstrByWidth(label.getString(), width);
        g.drawString(font, value, x - font.width(value), y, color, false);
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("journal.void_aperture." + key, args);
    }
}

