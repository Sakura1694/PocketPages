package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

final class Rails {
    static final PageInput vertical = new PageInput();
    static double grab = -1.0D;

    private static Screen owner;
    private static boolean mark;
    private static int observed = -1;
    private static int serial;
    private static int requested = -1;
    private static long refreshAfter;
    private static int pending = -1;
    private static int sending;
    private static long sendDeadline;

    static void trackTransfer(int token, long deadline) {
        sending = token;
        sendDeadline = deadline;
    }

    static void reset() {
        vertical.clear();
        grab = -1.0D;
        pending = -1;
    }

    static void close() {
        if (owner == null) return;
        owner = null;
        requested = -1;
        Arrays.fill(Pages.preview, null);
    }

    static void init(Screen screen) {
        reset();
        sending = 0;
        if ((Client.inventory(screen) || screen instanceof ContainerScreen) && screen != owner) close();
        requested = -1;
    }

    static boolean busy() {
        return sending != 0 || Client.turns.waiting(Pages.shown) || vertical.waiting(Pages.firstRow);
    }

    static boolean book(AbstractContainerScreen<?> s) {
        return s instanceof InventoryScreen inv && inv.getRecipeBookComponent().isVisible();
    }

    static boolean open(AbstractContainerScreen<?> s) {
        return s == owner && !book(s);
    }

    static void toggle(AbstractContainerScreen<?> s) {
        if (open(s)) {
            close();
            return;
        }
        if (s instanceof InventoryScreen inv && book(s)) {
            inv.getRecipeBookComponent().toggleVisibility();
            s.init(Minecraft.getInstance(), s.width, s.height);
        }
        owner = s;
        requested = -1;
        refreshAfter = 0L;
    }

    static void tick(AbstractContainerScreen<?> s) {
        long now = Util.getMillis();
        if (sending != 0) {
            if (Pages.receipt != null && Pages.receipt.token() == sending) {
                if (!Pages.receipt.error().isEmpty()) {
                    Pages.notice = Pages.receipt.error();
                    Pages.revision++;
                }
                sending = 0;
            } else if (now > sendDeadline) {
                sending = 0;
                Pages.notice = "转移超时，请核对物品";
                Pages.revision++;
            } else {
                return;
            }
        }

        int page = Client.turns.flush(Pages.shown, now);
        if (page >= 0) {
            Pages.NET.sendToServer(new Pages.Action("page", page, 0, "", Client.menuId(s), Pages.shown));
        }

        int next = vertical.flush(Pages.firstRow, now);
        if (next >= 0) {
            if (open(s) && requested == Pages.shown) rememberWindow();
            Pages.NET.sendToServer(new Pages.Action("row", next, 0, "", Client.menuId(s), Pages.shown));
        }

        if (!busy() && pending >= 0) {
            int i = Rows.physical(pending, Pages.firstRow);
            pending = -1;
            LocalPlayer player = Minecraft.getInstance().player;
            if (i >= 0 && Tools.target == Pages.shown && Client.visible(s)
                    && s.getMenu().getCarried().isEmpty() && player != null) {
                if (mark) {
                    Tools.send(s, "lock", i);
                    return;
                }
                ItemStack item = player.getInventory().getItem(i);
                if (!item.isEmpty()) {
                    Minecraft.getInstance().setScreen(new EditorScreen(s, i, item.copy(), s.width / 2, s.height / 2));
                }
            }
        }

        if (open(s) && Pages.rows > 3 && !busy()
                && (requested != Pages.shown || (observed != Pages.indexVersion && now >= refreshAfter))) {
            if (requested != Pages.shown) {
                serial++;
                requested = Pages.shown;
            }
            observed = Pages.indexVersion;
            refreshAfter = now + 200L;
            Pages.NET.sendToServer(new Pages.Action("preview", serial, 0, "", Client.menuId(s), Pages.shown));
        }
    }

    static void rememberWindow() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        for (int r = 0; r < 3; r++) {
            ItemStack[] items = new ItemStack[9];
            int[] counts = new int[9];
            int mask = 0;
            for (int c = 0; c < 9; c++) {
                int i = 9 + r * 9 + c;
                items[c] = player.getInventory().getItem(i).copy();
                counts[c] = items[c].getCount() + Pages.extraAt(i);
                if (Organize.locked(Pages.locks, i)) mask |= 1 << c;
            }
            Pages.preview[Pages.firstRow + r] = new Pages.Preview(Pages.shown, serial, Pages.firstRow + r, items, counts, mask);
        }
    }

    record Grid(int x, int y, int rail, int top, int start, int tabs, int panelX, int panelY, int unit) {
        int tab(double mx, double my) {
            if (mx < this.rail || mx >= this.rail + 18 || my < this.top || my >= this.top + 15 * this.tabs) return -1;
            return this.start + (int) (my - this.top) / 15;
        }

        boolean track(double mx, double my) {
            return mx >= this.x + 162 && mx < this.x + 170 && my >= this.y && my < this.y + 54;
        }

        boolean main(double mx, double my) {
            return mx >= this.x && mx < this.x + 162 && my >= this.y && my < this.y + 54;
        }

        boolean panel(double mx, double my) {
            return mx >= this.panelX - 6 && mx < this.panelX + 9 * this.unit + 6
                && my >= this.panelY - 18 && my < this.panelY + Pages.rows * this.unit + 6;
        }

        int cell(double mx, double my) {
            if (mx < this.panelX || mx >= this.panelX + 9 * this.unit
                    || my < this.panelY || my >= this.panelY + Pages.rows * this.unit) return -1;
            return 9 + 9 * ((int) (my - this.panelY) / this.unit) + ((int) (mx - this.panelX) / this.unit);
        }
    }

    static Grid grid(AbstractContainerScreen<?> s) {
        for (Slot slot : s.getMenu().slots) {
            if (Tools.main(slot) && slot.isActive() && slot.getSlotIndex() == 9) {
                int x = s.getGuiLeft() + slot.x - 1;
                int y = s.getGuiTop() + slot.y - 1;
                int tabs = Math.min(Pages.SIZE, 5);
                int start = Math.max(0, Math.min(Pages.SIZE - tabs, Pages.shown - 2));
                int rail = s.getGuiLeft() - 19;
                int edge = Tools.chest(s) ? Tools.chestLayout(s).edge() : rail;
                int unit = ChestLayout.unit(edge, s.height, Pages.rows);
                return new Grid(
                    x, y, rail, Math.min(y, s.height - 15 * tabs - 1),
                    start, tabs, edge - 7 - unit * 9, (s.height - Pages.rows * unit + 12) / 2, unit
                );
            }
        }
        return null;
    }

    static boolean scroll(AbstractContainerScreen<?> s, double x, double y, double delta) {
        Grid g = grid(s);
        if (g == null) return false;
        if (sending != 0) return true;
        if (!book(s) && g.tab(x, y) >= 0) {
            if (!vertical.waiting(Pages.firstRow)) {
                Client.turns.wheel(delta, Util.getMillis(), Pages.shown, Pages.SIZE);
            }
            return true;
        }
        if (g.main(x, y) || g.track(x, y)) {
            if (Pages.rows <= 3) return false;
            if (!Client.turns.waiting(Pages.shown)) {
                vertical.wheel(delta, Util.getMillis(), Pages.firstRow, Pages.rows - 2, false);
            }
            return true;
        }
        return open(s) && g.panel(x, y);
    }

    static boolean drag(AbstractContainerScreen<?> s, double y) {
        Grid g = grid(s);
        if (grab < 0.0D || g == null) return false;
        vertical.choose(Rows.fromHandle(y - g.y() - grab, Pages.rows), Util.getMillis());
        return true;
    }

    static boolean click(AbstractContainerScreen<?> s, double x, double y, int b) {
        Grid g = grid(s);
        if (g == null) return false;
        boolean free = !busy();
        ItemStack held = s.getMenu().getCarried();

        int tab = g.tab(x, y);
        if (!book(s) && tab >= 0) {
            if (free && b == 0) {
                Client.turns.choose(tab, Util.getMillis());
            } else if (free && b == 1) {
                if (held.isEmpty()) {
                    // Right-click left page rail to expand/collapse overview
                    toggle(s);
                } else if (tab != Pages.shown && !(s instanceof CreativeModeInventoryScreen)) {
                    sending = MoveScreen.send(Client.menuId(s), Pages.shown, Pages.firstRow, -1, held, 0, tab);
                    sendDeadline = Util.getMillis() + 5000L;
                }
            }
            return true;
        }

        if (g.track(x, y)) {
            if (free && b == 0 && Pages.rows > 3) {
                double at = y - g.y() - Rows.handle(Pages.firstRow, Pages.rows);
                grab = (at >= 0.0D && at < Rows.thumb(Pages.rows)) ? at : (Rows.thumb(Pages.rows) / 2.0D);
                drag(s, y);
            }
            return true;
        }

        if (open(s) && g.panel(x, y)) {
            int i = g.cell(x, y);
            if (free && i >= 9 && (b == 0 || b == 1)) {
                Tools.highlight = i;
                Tools.target = Pages.shown;
                Tools.expires = System.currentTimeMillis() + 4000L;
                if (Rows.physical(i, Pages.firstRow) < 0) {
                    vertical.choose(Rows.center(i, Pages.rows), Util.getMillis());
                }
                mark = (b == 0 && Tools.lockMode);
                if ((b == 1 || mark) && held.isEmpty() && Client.visible(s)) {
                    pending = i;
                }
            }
            return true;
        }
        return false;
    }

    static void draw(AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my) {
        Grid a = grid(s);
        if (a == null) return;
        Font font = Minecraft.getInstance().font;
        int tab = a.tab(mx, my);
        String tip = "";

        if (!book(s)) {
            for (int i = 0; i < a.tabs(); i++) {
                int p = i + a.start();
                Tools.tile(g, a.rail(), a.top() + 15 * i, 18, Integer.toString(p + 1), tab == p, p == Pages.shown);
            }
            if (tab >= 0) {
                if (BatchSelect.hasSelection() && tab != Pages.shown) {
                    tip = "左键将已选 " + BatchSelect.count() + " 格移至 " + Pages.pageName(tab);
                } else {
                    tip = Pages.pageName(tab) + " · 左键切页 · 右键" + (open(s) ? "收起" : "展开");
                }
            }
        }

        // Scrollbar track
        int x = a.x() + 162;
        int y = a.y();
        int pos = (vertical.target < 0) ? Pages.firstRow : Rows.clamp(vertical.target, Pages.rows);
        int top = y + Rows.handle(pos, Pages.rows);
        int h = Rows.thumb(Pages.rows);
        g.fill(x, y, x + 8, y + 54, 0xFF292929);
        g.fill(x + 1, y + 1, x + 7, y + 53, 0xFF555555);
        g.fill(x + 1, top, x + 7, top + h, (Pages.rows == 3) ? 0xFF898989 : 0xFFEEEEEE);
        g.fill(x + 2, top + 1, x + 7, top + h, 0xFF777777);
        g.fill(x + 2, top + 1, x + 6, top + h - 1,
            (Pages.rows == 3) ? 0xFF858585 : ((a.track(mx, my) || grab >= 0.0D) ? 0xFFAFCAFA : 0xFFBCBCBC));

        if (a.track(mx, my) || grab >= 0.0D) {
            tip = (Pages.rows == 3)
                ? "共 3 行 · 在页面设置中增加行数"
                : ("第 " + (pos + 1) + "-" + (pos + 3) + " 行 / 共 " + Pages.rows + " 行");
        }
        if (open(s)) overview(s, a, g, mx, my);
        if (!tip.isEmpty()) g.renderTooltip(font, Client.text(tip), mx, my);
    }

    /** Vanilla-authentic 3D beveled slot frame */
    private static void drawVanillaSlot(GuiGraphics g, int x, int y, int size, boolean inWindow, boolean hovered, boolean selected) {
        // Top & left dark bevel (#373737)
        g.fill(x, y, x + size - 1, y + 1, 0xFF373737);
        g.fill(x, y, x + 1, y + size - 1, 0xFF373737);
        // Bottom & right bright bevel (#FFFFFF)
        g.fill(x + 1, y + size - 1, x + size, y + size, 0xFFFFFFFF);
        g.fill(x + size - 1, y + 1, x + size, y + size, 0xFFFFFFFF);
        // Slot interior (#8B8B8B vanilla, slightly brighter inside active 3-row viewport)
        int bg = inWindow ? 0xFF989898 : 0xFF8B8B8B;
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, bg);

        if (selected) {
            g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0x553B82F6);
            g.renderOutline(x, y, size, size, 0xFF60A5FA);
        }
        if (hovered) {
            g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0x80FFFFFF);
        }
    }

    static void overview(AbstractContainerScreen<?> s, Grid a, GuiGraphics g, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        int x = a.panelX();
        int y = a.panelY();
        int u = a.unit();
        int w = u * 9;
        int h = u * Pages.rows;
        int hover = a.cell(mx, my);

        // Vanilla-style container panel border
        g.fill(x - 6, y - 18, x + w + 6, y + h + 6, 0xFF000000);
        g.fill(x - 5, y - 17, x + w + 5, y + h + 5, 0xFFFFFFFF);
        g.fill(x - 3, y - 15, x + w + 5, y + h + 5, 0xFF555555);
        g.fill(x - 3, y - 15, x + w + 3, y + h + 3, 0xFFC6C6C6);

        String title = Pages.pageName(Pages.shown) + " · " + (Pages.rows * 9) + " 格";
        g.drawString(mc.font, mc.font.plainSubstrByWidth(title, w), x, y - 12, 0x404040, false);

        ItemStack focus = ItemStack.EMPTY;
        int amount = 0;

        for (int r = 0; r < Pages.rows; r++) {
            Pages.Preview data = Pages.preview[r];
            boolean loaded = (requested == Pages.shown && data != null && data.page() == Pages.shown && data.serial() == serial);
            for (int c = 0; c < 9; c++) {
                int id = 9 + r * 9 + c;
                int phys = Rows.physical(id, Pages.firstRow);
                int left = x + c * u;
                int top = y + r * u;

                ItemStack item = (phys >= 0)
                    ? mc.player.getInventory().getItem(phys)
                    : (loaded ? data.items()[c] : ItemStack.EMPTY);
                int count = (phys >= 0)
                    ? (item.getCount() + Pages.extraAt(phys))
                    : (loaded ? data.counts()[c] : 0);
                boolean locked = (phys >= 0)
                    ? Organize.locked(Pages.locks, phys)
                    : (loaded && (data.locked() & (1 << c)) != 0);

                drawVanillaSlot(g, left, top, u, phys >= 0, id == hover, BatchSelect.isSelected(id));

                if (!item.isEmpty()) {
                    g.pose().pushPose();
                    g.pose().translate(left, top, 0.0F);
                    g.pose().scale(u / 18.0F, u / 18.0F, 1.0F);
                    g.renderItem(item, 1, 1);
                    if (count < 100) {
                        g.renderItemDecorations(mc.font, item, 1, 1, (count > 1) ? Integer.toString(count) : null);
                    } else {
                        g.pose().translate(17.0F, 10.0F, 200.0F);
                        g.pose().scale(0.77F, 0.77F, 1.0F);
                        String txt = Integer.toString(count);
                        g.drawString(mc.font, txt, -mc.font.width(txt), 0, 0xADFF2F);
                    }
                    g.pose().popPose();
                }

                if (locked) {
                    int m = Math.max(2, u / 4);
                    g.fill(left + 1, top + 1, left + 1 + m, top + 1 + m, 0xFFFFD34E);
                }
                if (hover == id) {
                    focus = item;
                    amount = count;
                }
            }
        }

        // Viewport highlight rectangle around the currently active 3 rows
        g.renderOutline(x - 1, y + Pages.firstRow * u - 1, w + 2, 3 * u + 2, 0xFF8EDB7F);

        if (hover >= 9) {
            String name = focus.isEmpty() ? "空格" : (focus.getHoverName().getString() + " ×" + amount);
            String hint = "第 " + ((hover - 9) / 9 + 1) + " 行 · "
                + (Tools.lockMode ? "左键切换锁定" : "左键定位 / Ctrl多选")
                + ((Tools.chest(s) || !s.getMenu().getCarried().isEmpty()) ? "" : " · 右键编辑");
            g.renderTooltip(mc.font, List.of(Client.text(name), Client.text("§7" + hint)), Optional.empty(), mx, my);
        }
    }
}
