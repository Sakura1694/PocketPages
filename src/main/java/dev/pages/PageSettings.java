package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.BitSet;
import java.util.List;

public final class PageSettings extends Screen {
    private static final int PANEL_W = 368;
    private static final int PANEL_H = 250;
    private static final int TRACK_H = 160;
    private static final int VISIBLE_ROWS = 8;

    private static int sequence;

    private final Screen parent;
    private final BitSet batchChecked = new BitSet(Limits.MAX_PAGES);

    private PageDraft draft;
    private int x;
    private int y;
    private int request;
    private int grab = -1;
    private long deadline;
    private String error = "";
    private String feedback = "";

    private EditBox nameBox;
    private EditBox countBox;
    private Button saveBtn;
    private Button lessRowsBtn;
    private Button moreRowsBtn;
    private Button selectAllBtn;

    private final Button[] typeBtns = new Button[ItemClassifier.GROUPS.length - 1];
    private final Button[] factorBtns = new Button[4];

    public PageSettings(Screen parent) {
        super(Component.literal("页面设置"));
        this.parent = parent;
    }

    private Button smallBtn(int dx, int dy, int w, int h, String title, Runnable action) {
        return addRenderableWidget(
            Button.builder(Component.literal(title), b -> action.run())
                  .bounds(this.x + dx, this.y + dy, w, h)
                  .build()
        );
    }

    @Override
    protected void init() {
        this.x = (this.width - PANEL_W) / 2;
        this.y = (this.height - PANEL_H) / 2;

        smallBtn(PANEL_W - 82, PANEL_H - 26, 72, 18, "取消", this::onClose);

        if (this.draft == null) {
            if (this.deadline == 0L && this.error.isEmpty()) {
                send(-1, List.of());
            }
            return;
        }

        this.selectAllBtn = smallBtn(9, 192, 50, 16, "全选", this::toggleSelectAll);
        smallBtn(61, 192, 50, 16, "反选", this::invertSelection);

        this.nameBox = addRenderableWidget(
            new EditBox(this.font, this.x + 126, this.y + 24, 232, 16, Component.literal("本页名称"))
        );
        this.nameBox.setMaxLength(24);
        this.nameBox.setResponder(s -> {
            this.draft.rename(s);
            clearMessages();
        });

        for (int i = 0; i < this.typeBtns.length; i++) {
            int groupId = i + 1;
            int col = i % 5;
            int row = i / 5;
            this.typeBtns[i] = smallBtn(
                126 + col * 47, 56 + row * 18, 45, 16,
                ItemClassifier.GROUPS[groupId],
                () -> {
                    this.draft.toggle(groupId);
                    updateControls();
                }
            );
        }

        for (int i = 0; i < 4; i++) {
            int mult = 1 << i;
            this.factorBtns[i] = smallBtn(
                126 + i * 44, 108, 42, 16, "×" + mult,
                () -> {
                    this.draft.factor(mult);
                    updateControls();
                }
            );
        }

        this.lessRowsBtn = smallBtn(182, 130, 18, 16, "-", () -> resizeRows(-1));
        this.moreRowsBtn = smallBtn(236, 130, 18, 16, "+", () -> resizeRows(1));

        smallBtn(292, 130, 18, 16, "-", () -> adjustPageCount(-1));
        this.countBox = addRenderableWidget(
            new EditBox(this.font, this.x + 312, this.y + 130, 26, 16, Component.literal("总页数"))
        );
        this.countBox.setMaxLength(2);
        this.countBox.setFilter(s -> s.matches("[0-9]*"));
        this.countBox.setValue(Integer.toString(this.draft.size));
        smallBtn(340, 130, 18, 16, "+", () -> adjustPageCount(1));

        smallBtn(126, 166, 56, 16, "同步分类", () -> applyBatch(true, false, false));
        smallBtn(184, 166, 56, 16, "同步倍率", () -> applyBatch(false, true, false));
        smallBtn(242, 166, 56, 16, "同步行数", () -> applyBatch(false, false, true));
        smallBtn(300, 166, 58, 16, "同步全部", () -> applyBatch(true, true, true));

        this.saveBtn = smallBtn(PANEL_W - 160, PANEL_H - 26, 74, 18, "保存全部",
            () -> send(this.draft.current, this.draft.snapshot()));

        this.countBox.setResponder(s -> {
            int n = parseTotalPages();
            this.saveBtn.active = (n >= 1 && n <= Limits.MAX_PAGES);
            if (!this.saveBtn.active) {
                this.error = "页数范围 1 至 " + Limits.MAX_PAGES;
                return;
            }
            this.error = "";
            int before = this.draft.current;
            this.draft.resize(n);
            this.batchChecked.clear(this.draft.size, Limits.MAX_PAGES);
            if (this.draft.current != before) {
                showCurrent();
            } else {
                updateSelectAllLabel();
            }
        });

        showCurrent();
    }

    private void clearMessages() {
        this.error = "";
        this.feedback = "";
    }

    private void showCurrent() {
        this.nameBox.setValue(this.draft.entry().name());
        this.nameBox.setHint(Component.literal("第" + (this.draft.current + 1) + "页"));
        updateControls();
    }

    private void updateControls() {
        PageDraft.Entry cur = this.draft.entry();
        this.lessRowsBtn.active = (cur.rows() > Rows.MIN);
        this.moreRowsBtn.active = (cur.rows() < Rows.MAX);

        for (int i = 0; i < this.typeBtns.length; i++) {
            boolean selected = ItemClassifier.matches(cur.groups(), i + 1);
            String base = ItemClassifier.GROUPS[i + 1];
            this.typeBtns[i].setMessage(Component.literal(selected ? ("§e" + base) : base));
        }
        for (int i = 0; i < 4; i++) {
            this.factorBtns[i].active = (cur.factor() != (1 << i));
        }
        updateSelectAllLabel();
    }

    private void updateSelectAllLabel() {
        if (this.selectAllBtn == null || this.draft == null) return;
        int checked = this.batchChecked.cardinality();
        this.selectAllBtn.setMessage(Component.literal(checked >= this.draft.size ? "全不选" : "全选"));
    }

    private void toggleSelectAll() {
        if (this.draft == null) return;
        if (this.batchChecked.cardinality() >= this.draft.size) {
            this.batchChecked.clear();
        } else {
            this.batchChecked.set(0, this.draft.size);
        }
        clearMessages();
        updateSelectAllLabel();
    }

    private void invertSelection() {
        if (this.draft == null) return;
        this.batchChecked.flip(0, this.draft.size);
        clearMessages();
        updateSelectAllLabel();
    }

    private void applyBatch(boolean copyGroups, boolean copyFactor, boolean copyRows) {
        if (this.draft == null) return;
        if (this.batchChecked.isEmpty()) {
            this.error = "请先在左侧勾选目标页";
            this.feedback = "";
            return;
        }
        PageDraft.Entry src = this.draft.entry();
        int applied = 0;
        for (int i = 0; i < this.draft.size; i++) {
            if (!this.batchChecked.get(i) || i == this.draft.current) continue;
            PageDraft.Entry old = this.draft.at(i);
            int groups = copyGroups ? src.groups() : old.groups();
            int factor = copyFactor ? src.factor() : old.factor();
            int rows = copyRows ? src.rows() : old.rows();
            this.draft.setAt(i, new PageDraft.Entry(old.name(), groups, factor, rows));
            applied++;
        }
        this.error = "";
        this.feedback = (applied > 0)
            ? ("已批量同步至 " + applied + " 个页面（需点击保存生效）")
            : "仅勾选了当前页，未改动其他页面";
    }

    private void resizeRows(int step) {
        int next = Math.max(Rows.MIN, Math.min(Rows.MAX, this.draft.entry().rows() + step));
        this.draft.rows(next);
        clearMessages();
        updateControls();
    }

    private int parseTotalPages() {
        String s = this.countBox.getValue();
        return s.isEmpty() ? 0 : Integer.parseInt(s);
    }

    private void adjustPageCount(int delta) {
        int next = Math.max(1, Math.min(Limits.MAX_PAGES, parseTotalPages() + delta));
        this.countBox.setValue(Integer.toString(next));
    }

    private void send(int page, List<PageDraft.Entry> entries) {
        if (this.deadline != 0L) return;
        this.request = ++sequence;
        this.deadline = Util.getMillis() + 8000L;
        Pages.NET.sendToServer(new Pages.Configure(this.request, page, entries));
    }

    @Override
    public void tick() {
        if (this.deadline == 0L) return;
        if (Pages.configReply != null && Pages.configReply.request() == this.request) {
            this.deadline = 0L;
            if (!Pages.configReply.error().isEmpty()) {
                this.error = Pages.configReply.error();
                return;
            }
            if (this.draft == null) {
                this.draft = new PageDraft(Pages.configReply.entries(), Pages.configReply.selected());
                rebuildWidgets();
            } else {
                onClose();
            }
        } else if (Util.getMillis() > this.deadline) {
            this.deadline = 0L;
            this.error = "请求超时，请重新打开确认";
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return this.deadline != 0L || super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.deadline != 0L && (this.draft != null || key != 256)) return true;
        return super.keyPressed(key, scan, mods);
    }

    private int maxScroll() {
        return Math.max(0, this.draft.size - VISIBLE_ROWS);
    }

    private int thumbHeight() {
        return Math.max(16, TRACK_H * VISIBLE_ROWS / Math.max(VISIBLE_ROWS, this.draft.size));
    }

    private int thumbOffset() {
        int max = maxScroll();
        return max <= 0 ? 0 : (TRACK_H - thumbHeight()) * this.draft.first / max;
    }

    private int rowRight() {
        return this.x + (maxScroll() > 0 ? 105 : 112);
    }

    private void dragTo(double my) {
        int max = maxScroll();
        int track = TRACK_H - thumbHeight();
        if (max > 0 && track > 0) {
            this.draft.scrollTo((int) Math.round((my - this.y - 26.0D - this.grab) * max / track));
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (this.draft != null && mx >= this.x + 8 && mx < this.x + 114
                && my >= this.y + 25 && my < this.y + 26 + TRACK_H) {
            this.draft.scrollTo(this.draft.first - (int) Math.signum(delta));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.deadline != 0L && this.draft != null) return true;
        if (this.draft != null && button == 0 && my >= this.y + 26 && my < this.y + 26 + TRACK_H) {
            if (maxScroll() > 0 && mx >= this.x + 106 && mx < this.x + 114) {
                int at = (int) (my - this.y - 26.0D) - thumbOffset();
                this.grab = (at >= 0 && at < thumbHeight()) ? at : (thumbHeight() / 2);
                dragTo(my);
                return true;
            }
            int left = this.x + 9;
            if (mx >= left && mx < rowRight()) {
                int n = this.draft.first + (int) ((my - this.y - 26.0D) / 20.0D);
                if (n < this.draft.size) {
                    if (mx < left + 16) {
                        this.batchChecked.flip(n);
                        clearMessages();
                        updateSelectAllLabel();
                    } else if (n != this.draft.current) {
                        setFocused(null);
                        this.draft.select(n);
                        showCurrent();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && this.grab >= 0) {
            dragTo(my);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        this.grab = -1;
        return super.mouseReleased(mx, my, button);
    }

    private void drawDirectory(GuiGraphics g, int mx, int my) {
        int left = this.x + 9;
        int right = rowRight();
        g.drawString(this.font, "页面目录", left, this.y + 11, 0x333333, false);

        int checkedCount = this.batchChecked.cardinality();
        String info = checkedCount > 0
            ? ("已勾 " + checkedCount)
            : ((this.draft.first + 1) + "-" + Math.min(this.draft.size, this.draft.first + VISIBLE_ROWS) + "/" + this.draft.size);
        g.drawString(this.font, info, this.x + 112 - this.font.width(info), this.y + 11,
            checkedCount > 0 ? 0x1D4ED8 : 0x444444, false);

        for (int i = 0; i < VISIBLE_ROWS && this.draft.first + i < this.draft.size; i++) {
            int n = this.draft.first + i;
            int top = this.y + 26 + i * 20;
            boolean over = (mx >= left && mx < right && my >= top && my < top + 19);
            boolean active = (n == this.draft.current);
            boolean checked = this.batchChecked.get(n);

            g.fill(left, top, right, top + 19, 0xFF161616);
            g.fill(left + 1, top + 1, right - 1, top + 18, active ? 0xFFA6CEFF : (over ? 0xFFFFFFFF : 0xFFADADAD));
            g.fill(left + 2, top + 2, right - 2, top + 17, active ? 0xFF44658B : (over ? 0xFF858991 : 0xFF666666));

            int cx = left + 4;
            int cy = top + 4;
            g.fill(cx, cy, cx + 11, cy + 11, 0xFF222222);
            g.fill(cx + 1, cy + 1, cx + 10, cy + 10, checked ? 0xFF3B82F6 : 0xFF4B5563);
            if (checked) g.drawString(this.font, "✓", cx + 2, cy + 1, 0xFFFFFFFF, false);

            String label = this.draft.at(n).name();
            if (label.isBlank()) label = "第" + (n + 1) + "页";
            int textMaxW = right - (left + 18) - 4;
            g.drawString(this.font, this.font.plainSubstrByWidth(label, textMaxW),
                left + 18, top + 5, active ? 0xFFFFE799 : 0xFFFFFFFF, true);
        }

        if (maxScroll() > 0) {
            int barY = this.y + 26 + thumbOffset();
            g.fill(this.x + 106, this.y + 26, this.x + 113, this.y + 26 + TRACK_H, 0xFF272727);
            g.fill(this.x + 107, barY, this.x + 112, barY + thumbHeight(), 0xFFEEEEEE);
        }
        g.drawString(this.font, "勾选左侧框可批量同步", left, this.y + 214, 0x505050, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        renderBackground(g);
        g.fill(this.x, this.y, this.x + PANEL_W, this.y + PANEL_H, 0xFF111111);
        g.fill(this.x + 1, this.y + 1, this.x + PANEL_W - 1, this.y + PANEL_H - 1, 0xFFFFFFFF);
        g.fill(this.x + 3, this.y + 3, this.x + PANEL_W - 1, this.y + PANEL_H - 1, 0xFF555555);
        g.fill(this.x + 3, this.y + 3, this.x + PANEL_W - 3, this.y + PANEL_H - 3, 0xFFC6C6C6);

        int ink = 0x333333;
        if (this.draft == null) {
            g.drawString(this.font, this.error.isEmpty() ? "正在读取页面配置…" : this.error,
                this.x + 16, this.y + 25, ink, false);
            super.render(g, mx, my, partialTick);
            return;
        }

        g.fill(this.x + 118, this.y + 8, this.x + 119, this.y + PANEL_H - 8, 0xFF8A8A8A);
        drawDirectory(g, mx, my);

        g.drawString(this.font, "第 " + (this.draft.current + 1) + " 页 · 页面名称", this.x + 126, this.y + 11, ink, false);
        g.drawString(this.font, "优先存入（可多选，不选为通用）", this.x + 126, this.y + 44, ink, false);

        int chosen = Integer.bitCount(this.draft.entry().groups());
        String ruleStat = (chosen == 0) ? "通用" : ("已选 " + chosen + " 项");
        g.drawString(this.font, ruleStat, this.x + 358 - this.font.width(ruleStat), this.y + 44, ink, false);

        g.drawString(this.font, "堆叠倍率", this.x + 126, this.y + 96, ink, false);
        int rows = this.draft.entry().rows();
        g.drawString(this.font, "本页容量: " + (rows * 9) + " 格", this.x + 270, this.y + 96, 0x404040, false);

        g.drawString(this.font, "本页行数", this.x + 126, this.y + 134, ink, false);
        g.drawCenteredString(this.font, rows + " 行", this.x + 218, this.y + 134, 0xFFFFFF);
        g.drawString(this.font, "总页数", this.x + 260, this.y + 134, ink, false);

        g.fill(this.x + 126, this.y + 150, this.x + 358, this.y + 151, 0xFF999999);
        g.drawString(this.font, "批量设置（将当前页参数同步至左侧勾选页）", this.x + 126, this.y + 154, 0x1E3A8A, false);

        String statusMsg;
        int statusColor;
        if (this.deadline != 0L) {
            statusMsg = "正在保存配置…";
            statusColor = 0x505050;
        } else if (!this.error.isEmpty()) {
            statusMsg = this.error;
            statusColor = 0x991B1B;
        } else if (!this.feedback.isEmpty()) {
            statusMsg = this.feedback;
            statusColor = 0x166534;
        } else {
            statusMsg = "切换页面会保留草稿，点保存全部生效";
            statusColor = 0x505050;
        }
        g.drawString(this.font, statusMsg, this.x + 126, this.y + 190, statusColor, false);

        super.render(g, mx, my, partialTick);

        for (int i = 0; i < this.typeBtns.length; i++) {
            if (ItemClassifier.matches(this.draft.entry().groups(), i + 1)) {
                g.renderOutline(this.typeBtns[i].getX(), this.typeBtns[i].getY(), 45, 16, 0xFFFFD65F);
            }
        }
    }
}
