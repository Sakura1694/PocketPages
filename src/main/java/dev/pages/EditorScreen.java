package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * Compact right-click item menu & item property editor.
 */
final class EditorScreen extends Screen {
    private static final int MODE_MENU = 0;
    private static final int MODE_COUNT = 1;
    private static final int MODE_ENCHANT = 2;
    private static final int MODE_ATTR = 3;
    private static final int MODE_DELETE = 4;
    private static final int MODE_DURABILITY = 5;
    private static final int MODE_RENAME = 6;

    private static final String[] PARTS = {"主手", "副手", "脚部", "腿部", "胸部", "头部"};

    private record MenuAction(String label, Runnable run) {}

    final Screen parent;
    final int index;
    final int mx;
    final int my;
    ItemStack stack;

    final EditSession session = new EditSession();
    boolean saved;
    int mode = MODE_MENU;
    int part = 0;
    int left, top, w, h;
    String error = "";

    EditBox valueBox;
    EditBox queryBox;
    EditBox nameBox;
    MultiLineEditBox loreBox;
    Checkbox skipBox;
    Checkbox unbreakableBox;
    Picker picker;
    Button submitBtn;
    boolean typedValue;
    final Button[] slotBtns = new Button[6];

    EditorScreen(Screen parent, int index, ItemStack stack, int mx, int my) {
        super(Client.text("物品操作"));
        this.parent = parent;
        this.index = index;
        this.stack = stack;
        this.mx = mx;
        this.my = my;
    }

    int maximum() {
        return (this.index < 9) ? this.stack.getMaxStackSize() : Storage.cap(this.stack, Pages.multiplier);
    }

    int amount() {
        return this.stack.isEmpty() ? 0 : (this.stack.getCount() + Pages.extraAt(this.index));
    }

    void change(int nextMode) {
        if (this.session.busy()) return;
        this.saved = false;
        this.typedValue = false;
        this.mode = nextMode;
        this.error = "";
        if (nextMode == MODE_DELETE && Pages.SKIP_DELETE.get()) {
            delete();
            return;
        }
        rebuildWidgets();
    }

    private EditBox field(int x, int y, int width, String initial, String label) {
        EditBox box = new EditBox(this.font, this.left + x, this.top + y, width, 16, Client.text(label));
        box.setMaxLength(128);
        box.setValue(initial);
        return addRenderableWidget(box);
    }

    private void confirmation(boolean skipPrompt) {
        Pages.SKIP_DELETE.set(skipPrompt);
        Pages.SKIP_DELETE.save();
    }

    @Override
    protected void init() {
        this.saved = false;
        this.typedValue = false;
        this.picker = null;
        this.skipBox = null;
        this.unbreakableBox = null;
        this.loreBox = null;

        if (this.mode == MODE_MENU) {
            initCompactMenu();
            return;
        }

        if (this.mode == MODE_ENCHANT || this.mode == MODE_ATTR) {
            this.w = 306;
            this.h = 214;
            centerPanel();
            this.picker = new Picker(this.left + 9, this.top + 52, this.mode == MODE_ENCHANT);
            this.queryBox = field(9, 28, 156, "", "搜索");
            this.queryBox.setHint(Client.text("搜索名称或注册名"));
            this.valueBox = field(175, 75, 121, "1", (this.mode == MODE_ENCHANT) ? "等级" : "加成");
            this.valueBox.setMaxLength(24);
            this.valueBox.setResponder(v -> edited());

            if (this.mode == MODE_ATTR) {
                for (int i = 0; i < 6; i++) {
                    int n = i;
                    this.slotBtns[i] = addRenderableWidget(
                        Button.builder(Client.text(PARTS[i]), b -> {
                            this.part = n;
                            refreshSlot();
                            if (!this.typedValue) loadValue();
                        }).bounds(this.left + 174 + (i % 3) * 42, this.top + 122 + (i / 3) * 20, 40, 18).build()
                    );
                }
                refreshSlot();
            }

            addActionButtons(174, 187, 40, 42);
            this.submitBtn.active = false;
            this.queryBox.setResponder(q -> {
                this.picker.list.filter(q);
                if (this.picker.list.selected == null) this.typedValue = false;
                this.saved = false;
                this.submitBtn.active = (this.picker.list.selected != null);
                this.error = "";
            });
            setInitialFocus(this.queryBox);
            return;
        }

        if (this.mode == MODE_COUNT) {
            this.w = 210;
            this.h = 104;
            centerPanel();
            this.valueBox = field(10, 40, this.w - 20, Integer.toString(amount()), "数量");
            this.valueBox.setResponder(v -> edited());
            setInitialFocus(this.valueBox);
            addActionButtons(8, this.h - 24, 62, 65);
            return;
        }

        if (this.mode == MODE_DURABILITY) {
            this.w = 220;
            this.h = 124;
            centerPanel();
            int remaining = Math.max(1, this.stack.getMaxDamage() - this.stack.getDamageValue());
            this.valueBox = field(10, 40, this.w - 20, Integer.toString(remaining), "耐久");
            this.valueBox.setResponder(v -> edited());
            boolean unb = this.stack.hasTag() && this.stack.getTag().getBoolean("Unbreakable");
            this.unbreakableBox = addRenderableWidget(
                new Checkbox(this.left + 10, this.top + 62, this.w - 20, 20, Client.text("不可破坏 (Unbreakable)"), unb)
            );
            setInitialFocus(this.valueBox);
            addActionButtons(8, this.h - 24, 66, 69);
            return;
        }

        if (this.mode == MODE_RENAME) {
            this.w = 250;
            this.h = 178;
            centerPanel();
            String curName = this.stack.hasCustomHoverName()
                ? this.stack.getHoverName().getString().replace('§', '&')
                : "";
            this.nameBox = field(10, 38, this.w - 20, curName, "自定义名称");
            this.nameBox.setMaxLength(128);
            this.nameBox.setHint(Client.text("留空恢复原名，支持 & 颜色码"));
            this.nameBox.setResponder(v -> edited());

            this.loreBox = addRenderableWidget(
                new MultiLineEditBox(
                    this.font, this.left + 10, this.top + 72, this.w - 20, 64,
                    Client.text("每行一条描述，支持 & 颜色码"), Client.text("物品描述")
                )
            );
            this.loreBox.setCharacterLimit(1500);
            this.loreBox.setValue(readExistingLore());
            this.loreBox.setValueListener(v -> edited());

            setInitialFocus(this.nameBox);
            addActionButtons(10, this.h - 24, 74, 78);
            return;
        }

        // MODE_DELETE
        this.w = 214;
        this.h = 104;
        centerPanel();
        this.skipBox = addRenderableWidget(
            new Checkbox(this.left + 10, this.top + 46, this.w - 20, 20, Client.text("不再询问"), false)
        );
        addRenderableWidget(Button.builder(Client.text("确认销毁"), b -> apply(false))
            .bounds(this.left + 8, this.top + this.h - 24, 95, 18).build());
        addRenderableWidget(Button.builder(Client.text("返回"), b -> change(MODE_MENU))
            .bounds(this.left + 111, this.top + this.h - 24, 95, 18).build());
    }

    private void initCompactMenu() {
        boolean emptySlot = this.stack.isEmpty();
        boolean direct = Pages.SKIP_DELETE.get();
        boolean canMove = !emptySlot && this.index >= 9 && Pages.SIZE > 1;
        boolean damageable = !emptySlot && this.stack.isDamageableItem();
        boolean hasClip = ClientClipboard.hasItem();

        List<MenuAction> actions = new ArrayList<>();
        if (emptySlot) {
            if (hasClip) {
                actions.add(new MenuAction("粘贴", this::sendPaste));
                actions.add(new MenuAction("清剪贴", () -> { ClientClipboard.clear(); onClose(); }));
            }
        } else {
            actions.add(new MenuAction("数量", () -> change(MODE_COUNT)));
            actions.add(new MenuAction("附魔", () -> change(MODE_ENCHANT)));
            actions.add(new MenuAction("属性", () -> change(MODE_ATTR)));
            actions.add(new MenuAction("改名", () -> change(MODE_RENAME)));
            if (damageable) {
                actions.add(new MenuAction("修复", this::sendRepair));
                actions.add(new MenuAction("耐久", () -> change(MODE_DURABILITY)));
            }
            actions.add(new MenuAction("复制", () -> { ClientClipboard.copy(this.stack, amount()); onClose(); }));
            actions.add(new MenuAction("剪切", () -> { ClientClipboard.copy(this.stack, amount()); delete(); }));
            if (hasClip) {
                actions.add(new MenuAction("粘贴", this::sendPaste));
            }
            if (canMove) {
                actions.add(new MenuAction("转移", () -> {
                    if (this.minecraft != null) this.minecraft.setScreen(new MoveScreen(this));
                }));
            }
            actions.add(new MenuAction(direct ? "§c销毁" : "销毁", () -> change(MODE_DELETE)));
            if (direct) {
                actions.add(new MenuAction("恢复确认", () -> { confirmation(false); change(MODE_MENU); }));
            }
        }

        this.w = 88;
        int gridRows = (actions.size() + 1) / 2;
        this.h = 24 + gridRows * 17 + 4;
        this.left = Math.max(0, Math.min(this.width - this.w, this.mx));
        this.top = Math.max(0, Math.min(this.height - this.h, this.my));

        for (int i = 0; i < actions.size(); i++) {
            int col = i % 2;
            int row = i / 2;
            int bx = this.left + 5 + col * 40;
            int by = this.top + 22 + row * 17;
            MenuAction act = actions.get(i);
            addRenderableWidget(
                Button.builder(Client.text(act.label()), b -> act.run().run())
                      .bounds(bx, by, 38, 15)
                      .build()
            );
        }
    }

    private void centerPanel() {
        this.left = (this.width - this.w) / 2;
        this.top = (this.height - this.h) / 2;
    }

    private void addActionButtons(int x, int y, int width, int step) {
        this.submitBtn = addRenderableWidget(
            Button.builder(Client.text("应用"), b -> apply(false)).bounds(this.left + x, this.top + y, width, 18).build()
        );
        addRenderableWidget(
            Button.builder(Client.text("返回"), b -> change(MODE_MENU)).bounds(this.left + x + step, this.top + y, width, 18).build()
        );
        addRenderableWidget(
            Button.builder(Client.text("完成"), b -> {
                if (this.typedValue || this.mode == MODE_DURABILITY || this.mode == MODE_RENAME) {
                    apply(true);
                } else {
                    onClose();
                }
            }).bounds(this.left + x + step * 2, this.top + y, width, 18).build()
        );
    }

    private String readExistingLore() {
        if (!this.stack.hasTag()) return "";
        CompoundTag display = this.stack.getTag().getCompound("display");
        if (!display.contains("Lore", 9)) return "";
        ListTag list = display.getList("Lore", 8);
        StringJoiner joiner = new StringJoiner("\n");
        for (int i = 0; i < list.size(); i++) {
            try {
                Component c = Component.Serializer.fromJson(list.getString(i));
                joiner.add((c != null ? c.getString() : list.getString(i)).replace('§', '&'));
            } catch (Exception ex) {
                joiner.add(list.getString(i));
            }
        }
        return joiner.toString();
    }

    private void edited() {
        this.typedValue = true;
        this.saved = false;
        this.error = "";
    }

    private void refreshSlot() {
        for (int i = 0; i < this.slotBtns.length; i++) {
            this.slotBtns[i].active = (i != this.part);
        }
    }

    private void loadValue() {
        if (this.picker.list.selected == null) return;
        this.error = "";
        this.valueBox.setValue(this.picker.current(this.stack, this.part));
        this.typedValue = false;
        setFocused(this.valueBox);
        this.valueBox.moveCursorToEnd();
        this.valueBox.setHighlightPos(0);
        this.submitBtn.active = true;
    }

    private void sendRepair() {
        if (this.session.busy()) return;
        int token = this.session.start(true, Util.getMillis());
        Pages.NET.sendToServer(new Pages.Action("repair", this.index, Pages.fingerprint(this.stack), "", 0.0D, 0, token));
    }

    private void sendPaste() {
        if (this.session.busy() || !ClientClipboard.hasItem()) return;
        int token = this.session.start(true, Util.getMillis());
        Pages.NET.sendToServer(new Pages.PasteItem(
            token, this.index, Pages.fingerprint(this.stack),
            ClientClipboard.getTemplate(), ClientClipboard.getTotalCount()
        ));
    }

    private void apply(boolean finish) {
        if (this.session.busy()) return;
        if (this.mode == MODE_DELETE) {
            if (this.skipBox != null && this.skipBox.selected()) confirmation(true);
            delete();
            return;
        }
        if (this.minecraft == null || this.minecraft.player == null
                || !ItemStack.matches(this.stack, this.minecraft.player.getInventory().getItem(this.index))) {
            this.saved = false;
            this.error = "物品已变化，请重新打开";
            return;
        }

        if (this.mode == MODE_RENAME) {
            int token = this.session.start(finish, Util.getMillis());
            this.error = "";
            this.saved = false;
            this.submitBtn.active = false;
            Pages.NET.sendToServer(new Pages.RenameLore(
                token, this.index, Pages.fingerprint(this.stack),
                this.nameBox.getValue(), this.loreBox.getValue()
            ));
            return;
        }

        if (this.picker != null && this.picker.list.selected == null) return;

        double v;
        try {
            v = Double.parseDouble(this.valueBox.getValue());
        } catch (NumberFormatException ex) {
            this.error = "请输入有效数字";
            return;
        }

        if (!Double.isFinite(v)
                || (this.mode == MODE_COUNT && (v < 1.0D || v > maximum() || v != (int) v))
                || (this.mode == MODE_ENCHANT && (v < 0.0D || v > 255.0D || v != (int) v))
                || (this.mode == MODE_ATTR && Math.abs(v) > 1024.0D)
                || (this.mode == MODE_DURABILITY && (v < 1.0D || v > this.stack.getMaxDamage() || v != (int) v))) {
            this.error = "超出范围或格式错误";
            return;
        }

        String id = (this.picker == null) ? "" : this.picker.list.selected.id();
        if (id.length() > 128) {
            this.error = "注册名过长";
            return;
        }

        String op = switch (this.mode) {
            case MODE_COUNT -> "count";
            case MODE_ENCHANT -> "enchant";
            case MODE_ATTR -> "attribute";
            case MODE_DURABILITY -> "durability";
            default -> "";
        };
        int extraParam = (this.mode == MODE_DURABILITY)
            ? ((this.unbreakableBox != null && this.unbreakableBox.selected()) ? 1 : 0)
            : this.part;

        int token = this.session.start(finish, Util.getMillis());
        this.error = "";
        this.saved = false;
        this.submitBtn.active = false;
        Pages.NET.sendToServer(new Pages.Action(op, this.index, Pages.fingerprint(this.stack), id, v, extraParam, token));
    }

    private void delete() {
        Pages.NET.sendToServer(new Pages.Action("delete", this.index, Pages.fingerprint(this.stack), "", 0.0D, 0));
        onClose();
    }

    @Override
    public void tick() {
        if (!this.session.busy() || this.minecraft == null || this.minecraft.player == null) return;
        ItemStack live = this.minecraft.player.getInventory().getItem(this.index);
        EditSession.Result result = this.session.poll(Pages.lastReply, Pages.fingerprint(live), Util.getMillis());
        if (result == EditSession.Result.WAIT) return;

        if (this.submitBtn != null) {
            this.submitBtn.active = (this.picker == null || this.picker.list.selected != null);
        }
        switch (result) {
            case SAVED, FINISHED -> {
                this.stack = live.copy();
                this.saved = true;
                this.typedValue = false;
                if (result == EditSession.Result.FINISHED) {
                    onClose();
                } else if (this.valueBox != null) {
                    setFocused(this.valueBox);
                    this.valueBox.moveCursorToEnd();
                    this.valueBox.setHighlightPos(0);
                }
            }
            case CHANGED -> this.error = "物品已变化，请重新打开";
            case REJECTED -> this.error = "未保存，请检查物品";
            case TIMEOUT -> this.error = "等待超时，请核对物品";
            default -> {}
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.session.busy() && key != 256) return true;
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return this.session.busy() || super.charTyped(c, mods);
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
    public boolean mouseClicked(double x, double y, int b) {
        if (this.session.busy()) return true;
        if (x < this.left || y < this.top || x >= this.left + this.w || y >= this.top + this.h) {
            onClose();
            return true;
        }
        if (this.picker != null && b == 0 && this.picker.contains(x, y)) {
            if (x >= this.picker.x + Picker.WIDTH - 7) {
                this.picker.dragging = true;
                this.picker.drag(y);
            } else {
                Choices.Entry entry = this.picker.at(x, y);
                if (entry != null) {
                    this.picker.list.selected = entry;
                    loadValue();
                }
            }
            return true;
        }
        int before = this.mode;
        boolean handled = super.mouseClicked(x, y, b);
        if (this.mode != before && this.minecraft != null && this.minecraft.screen == this) {
            if (this.picker != null) setFocused(this.queryBox);
            else if (this.mode == MODE_RENAME) setFocused(this.nameBox);
            else if (this.valueBox != null) setFocused(this.valueBox);
        }
        return handled;
    }

    @Override
    public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        if (this.picker != null && this.picker.dragging && b == 0) {
            this.picker.drag(y);
            return true;
        }
        return super.mouseDragged(x, y, b, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int b) {
        if (this.picker != null) this.picker.dragging = false;
        return super.mouseReleased(x, y, b);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        if (this.picker != null && this.picker.contains(x, y)) {
            this.picker.list.scrollTo(this.picker.list.first - (int) Math.signum(delta));
            return true;
        }
        return super.mouseScrolled(x, y, delta);
    }

    private void drawStatus(GuiGraphics g, int x, int y) {
        if (this.session.busy()) {
            g.drawString(this.font, "正在保存…", x, y, 0x404040, false);
        } else if (!this.error.isEmpty()) {
            g.drawString(this.font, this.error, x, y, 0x990000, false);
        } else if (this.saved) {
            g.drawString(this.font, "已保存", x, y, 0x19612A, false);
        }
    }

    private void drawPicker(GuiGraphics g, int mx, int my) {
        this.picker.draw(g, this.font, mx, my);
        int x = this.left + 175;
        int y = this.top;
        Choices.Entry selected = this.picker.list.selected;
        String title = (this.mode == MODE_ENCHANT) ? "附魔" : "属性";
        g.drawString(this.font, title + " · " + this.picker.list.matches.size() + " 项", x, y + 10, 0x404040, false);
        g.drawString(this.font, (selected == null) ? "请点击左侧列表" : this.font.plainSubstrByWidth(selected.name(), 121), x, y + 31, 0x202020, false);
        g.drawString(this.font, (this.mode == MODE_ENCHANT) ? "等级 0 至 255" : "加成 -1024 至 1024", x, y + 60, 0x404040, false);
        g.drawString(this.font, (this.mode == MODE_ENCHANT) ? "填 0 移除附魔" : "填 0 移除本项加成", x, y + 96, 0x505050, false);
        if (this.mode == MODE_ATTR) {
            g.drawString(this.font, "生效位置 · " + PARTS[this.part], x, y + 110, 0x404040, false);
        }
        drawStatus(g, x, y + 172);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        this.parent.render(g, -100, -100, partial);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);

        int x = this.left;
        int y = this.top;
        g.fill(x, y, x + this.w, y + this.h, 0xFF000000);
        g.fill(x + 1, y + 1, x + this.w - 1, y + this.h - 1, 0xFFFFFFFF);
        g.fill(x + 3, y + 3, x + this.w - 1, y + this.h - 1, 0xFF555555);
        g.fill(x + 3, y + 3, x + this.w - 3, y + this.h - 3, 0xFFC6C6C6);

        if (!this.stack.isEmpty()) {
            g.renderItem(this.stack, x + 5, y + 4);
            String title = this.stack.getHoverName().getString();
            int maxTextW = (this.picker == null) ? (this.w - 28) : 136;
            g.drawString(this.font, this.font.plainSubstrByWidth(title, maxTextW), x + 23, y + 8, 0x404040, false);
        } else {
            g.drawString(this.font, "空格操作", x + 6, y + 8, 0x404040, false);
        }

        if (this.mode == MODE_DELETE) {
            g.drawCenteredString(this.font, "永久销毁这组物品（" + amount() + " 个）？", x + this.w / 2, y + 29, 0xFF5555);
        } else if (this.mode == MODE_COUNT) {
            g.drawString(this.font, "数量  1 ~ " + maximum(), x + 10, y + 27, 0x404040, false);
            drawStatus(g, x + 10, y + this.h - 38);
        } else if (this.mode == MODE_DURABILITY) {
            g.drawString(this.font, "剩余耐久  1 ~ " + this.stack.getMaxDamage(), x + 10, y + 27, 0x404040, false);
            drawStatus(g, x + 10, y + this.h - 38);
        } else if (this.mode == MODE_RENAME) {
            g.drawString(this.font, "自定义名称", x + 10, y + 27, 0x404040, false);
            g.drawString(this.font, "物品描述（Lore，支持换行）", x + 10, y + 60, 0x404040, false);
            drawStatus(g, x + 10, y + this.h - 38);
        }

        if (this.picker != null) drawPicker(g, mx, my);
        super.render(g, mx, my, partial);

        if (this.picker != null) {
            Choices.Entry entry = this.picker.at(mx, my);
            if (entry != null) {
                g.renderComponentTooltip(this.font, List.of(Client.text(entry.name()), Client.text("§7" + entry.id())), mx, my);
            }
        }
        g.pose().popPose();
    }
}
