package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

final class MoveScreen extends Screen {
    private static int sequence;

    static int send(int container, int source, int offset, int slot, ItemStack item, int extra, int dest) {
        int id = ++sequence;
        Pages.NET.sendToServer(new Pages.Move(id, container, source, offset, slot, Pages.fingerprint(item), extra, dest));
        return id;
    }

    final EditorScreen editor;
    final int source = Pages.shown;
    final int offset = Pages.firstRow;
    final int extra;
    int x, y;
    int request;
    long deadline;
    String error = "";

    MoveScreen(EditorScreen editor) {
        super(Client.text("转移到其他页"));
        this.editor = editor;
        this.extra = Pages.extraAt(editor.index);
    }

    @Override
    protected void init() {
        this.x = (this.width - 300) / 2;
        this.y = (this.height - 226) / 2;
        for (int i = 0; i < Pages.SIZE; i++) {
            int dest = i;
            String name = (i < Pages.labels.size()) ? Pages.labels.get(i) : "";
            String label = name.isBlank() ? Pages.pageName(i) : ((i + 1) + " " + name);
            Button b = addRenderableWidget(
                Button.builder(Client.text(this.font.plainSubstrByWidth(label, 62)), w -> move(dest))
                      .bounds(this.x + 9 + (i % 4) * 71, this.y + 42 + (i / 4) * 19, 69, 18)
                      .tooltip(Tooltip.create(Client.text(Pages.pageName(i))))
                      .build()
            );
            b.active = (i != this.source && this.request == 0);
        }
        Button back = addRenderableWidget(Client.button(this.x + 222, this.y + 199, 68, "返回", this::onClose));
        back.active = (this.request == 0);
    }

    private void move(int dest) {
        if (this.request != 0 || dest == this.source) return;
        this.request = send(0, this.source, this.offset, this.editor.index, this.editor.stack, this.extra, dest);
        this.deadline = Util.getMillis() + 5000L;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        if (this.request == 0) return;
        if (Pages.receipt != null && Pages.receipt.token() == this.request) {
            if (Pages.receipt.error().isEmpty()) {
                this.editor.onClose();
                return;
            }
            this.error = Pages.receipt.error();
        } else if (Util.getMillis() > this.deadline) {
            this.error = "请求超时，请核对物品";
        } else {
            return;
        }
        this.request = 0;
        rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (this.request == 0 && this.minecraft != null) {
            this.minecraft.setScreen(this.editor);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        g.fill(this.x, this.y, this.x + 300, this.y + 226, 0xFF171717);
        g.fill(this.x + 1, this.y + 1, this.x + 299, this.y + 225, 0xFFFFFFFF);
        g.fill(this.x + 3, this.y + 3, this.x + 299, this.y + 225, 0xFF555555);
        g.fill(this.x + 3, this.y + 3, this.x + 297, this.y + 223, 0xFFC6C6C6);

        g.renderItem(this.editor.stack, this.x + 9, this.y + 8);
        int total = this.extra + this.editor.stack.getCount();
        g.drawString(this.font, "转移 · " + this.font.plainSubstrByWidth(this.editor.stack.getHoverName().getString(), 150) + " ×" + total,
            this.x + 31, this.y + 12, 0x333333, false);
        g.drawString(this.font, "选择目标页，整格转移（含储备），保留当前页", this.x + 10, this.y + 28, 0x444444, false);
        String msg = (this.request != 0) ? "正在转移…" : (this.error.isEmpty() ? "优先合并同类，跳过锁定格" : this.error);
        g.drawString(this.font, msg, this.x + 9, this.y + 205, this.error.isEmpty() ? 0x404040 : 0x992222, false);
        super.render(g, mx, my, partial);
    }
}
