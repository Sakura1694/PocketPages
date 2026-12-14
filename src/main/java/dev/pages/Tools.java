package dev.pages;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Mod.EventBusSubscriber(modid = "pocketpages", value = Dist.CLIENT)
public class Tools {
    static int highlight = -1;
    static int target = -1;
    static long expires;
    static boolean choosing;
    static boolean lockMode;

    static String confirm = "";
    static long until;
    static int seen;
    static long displayUntil;

    record Tool(String op, String label, String tip) {}

    static final List<Tool> orders = List.of(
        new Tool("o0", "分类", "按物品类型排序"),
        new Tool("o1", "模组", "按模组和注册名排序"),
        new Tool("o2", "数量", "按数量降序排列"),
        new Tool("back", "返回", "关闭排序方式选择")
    );

    static final Tool sort = new Tool("sort", "整理", "整理当前页");
    static final Tool order = new Tool("mode", "排序", "选择排序方式");

    // Removed "展开" (now triggered by right-clicking left rail), added "多选"
    static final List<Tool> bag = List.of(
        sort,
        new Tool("all", "全理", "整理全部页面，优先匹配各页分类"),
        order,
        new Tool("freeze", "锁页", "切换本页锁定"),
        new Tool("lockMode", "锁格", "开启后点格子切换锁定，再点一次结束"),
        new Tool("batch", "多选", "开启批量选择模式，选好后点左侧页码栏转移"),
        new Tool("find", "搜索", "搜索全部页面")
    );

    static final List<Tool> boxTools = List.of(
        new Tool("box", "理箱", "整理箱子"),
        sort,
        order,
        new Tool("put", "存同类", "只存箱中已有的物品"),
        new Tool("dump", "全存", "再次点击确认存入当前页"),
        new Tool("refill", "补货", "补满本页已有堆叠"),
        new Tool("take", "全取", "再次点击确认取到当前页")
    );

    static boolean chest(AbstractContainerScreen<?> s) {
        return s instanceof ContainerScreen && s.getMenu().getClass() == ChestMenu.class;
    }

    static void send(AbstractContainerScreen<?> s, String op, int slot) {
        Pages.NET.sendToServer(new Pages.Action("manage", slot, chest(s) ? s.getMenu().containerId : 0, op, 0.0D, Pages.shown));
    }

    @SubscribeEvent
    public static void init(ScreenEvent.Init.Post e) {
        choosing = false;
        lockMode = false;
        confirm = "";
        seen = Pages.revision;
        displayUntil = 0L;
        if (e.getScreen() instanceof ContainerScreen s && chest(s)) {
            send(s, "sync", 0);
        }
    }

    static ChestLayout chestLayout(AbstractContainerScreen<?> s) {
        return ChestLayout.at(s.getGuiLeft(), s.getGuiTop(), Rails.open(s));
    }

    static void tile(GuiGraphics g, int x, int y, int w, String label, boolean hover, boolean active) {
        if (g == null) return;
        g.fill(x, y, x + w, y + 15, 0xFF141414);
        g.fill(x + 1, y + 1, x + w - 1, y + 14, hover ? 0xFFFFFFFF : 0xFFBCBCBC);
        g.fill(x + 2, y + 2, x + w - 1, y + 14, 0xFF444444);
        g.fill(x + 2, y + 2, x + w - 2, y + 13, active ? 0xFF435977 : (hover ? 0xFF829099 : 0xFF737373));
        g.drawCenteredString(Minecraft.getInstance().font, label, x + w / 2, y + 3, active ? 0xFFF7DF76 : 0xFFFFFFFF);
    }

    static String toolbar(AbstractContainerScreen<?> s, double mx, double my, GuiGraphics g) {
        ChestLayout box = chest(s) ? chestLayout(s) : null;
        boolean top = (box == null || box.top());
        int x = (box == null) ? (s.getGuiLeft() - 18) : box.x();
        int y = (box == null) ? (s.getGuiTop() - ((s instanceof InventoryScreen) ? 17 : 46)) : box.y();
        Font font = Minecraft.getInstance().font;
        String op = "";
        String tip = "";

        if (box == null) {
            int cw = 44;
            int n = (Client.turns.target >= 0) ? Client.turns.target : Pages.shown;
            boolean over = (mx >= x && mx < x + cw && my >= y && my < y + 15);
            String num = (n + 1) + "/" + Pages.SIZE;
            String name = (n < Pages.labels.size()) ? Pages.labels.get(n) : "";
            String label = name.isEmpty()
                ? ((top && font.width(num + " 设置") <= cw - 4) ? (num + " 设置") : num)
                : font.plainSubstrByWidth((n + 1) + " " + name, cw - 5);
            tile(g, x, y, cw, label, over, Client.turns.waiting(Pages.shown));
            if (over) {
                op = "settings";
                tip = Pages.pageName(n) + " (" + num + ") · " + Organize.summary(Pages.rule) + " ×" + Pages.multiplier + " · 点击设置";
            }
            if (top) x += cw;
            else y += 15;
        }

        int w = (box == null) ? (choosing ? 36 : 24) : box.width();
        for (Tool t : choosing ? orders : (chest(s) ? boxTools : bag)) {
            boolean over = (mx >= x && mx < x + w && my >= y && my < y + 15);
            boolean armed = (t.op().equals(confirm) && Util.getMillis() < until);
            boolean frozen = (t.op().equals("freeze") && Pages.locks == -1);
            boolean marking = (t.op().equals("lockMode") && lockMode);
            boolean batching = (t.op().equals("batch") && BatchSelect.isModeActive());
            boolean selected = (choosing && t.op().equals("o" + Pages.mode));

            String caption = armed ? "确认" : (frozen ? "解页" : (marking || batching ? "完成" : t.label()));
            if (w == 26 && t.op().equals("put")) caption = "同类";
            if (w == 18) caption = armed ? "?" : caption.substring(0, 1);

            tile(g, x, y, w, caption, over, armed || frozen || marking || batching || selected);
            if (over) {
                op = t.op();
                tip = (t == order) ? ("本页按" + Organize.modes[Pages.mode] + "排序，点击选择") : t.tip();
            }
            if (top) x += w;
            else y += 15;
        }

        if (g != null && !tip.isEmpty()) g.renderTooltip(font, Client.text(tip), (int) mx, (int) my);
        return op;
    }

    static boolean main(Slot slot) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && slot != null && slot.container == p.getInventory()
            && slot.getSlotIndex() >= 9 && slot.getSlotIndex() < 36;
    }

    @SubscribeEvent
    public static void draw(ScreenEvent.Render.Post e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> s)) return;
        if (!Client.visible(s) && !chest(s)) return;

        GuiGraphics g = e.getGuiGraphics();
        for (Slot slot : s.getMenu().slots) {
            if (!main(slot)) continue;
            int i = slot.getSlotIndex();
            int x = s.getGuiLeft() + slot.x;
            int y = s.getGuiTop() + slot.y;
            int extra = Pages.extraAt(i);
            if (extra > 0) {
                g.pose().pushPose();
                g.pose().translate(x + 16, y, 230.0F);
                g.pose().scale(0.65F, 0.65F, 1.0F);
                Font font = Minecraft.getInstance().font;
                String amount = "+" + extra;
                g.drawString(font, amount, -font.width(amount), 0, 0x73FF73);
                g.pose().popPose();
            }
            if (Organize.locked(Pages.locks, i)) {
                g.fill(x, y, x + 5, y + 5, 0xFF704800);
                g.fill(x + 1, y + 1, x + 4, y + 4, 0xFFFFD34E);
            }
            if (target == Pages.shown && Rows.logical(i, Pages.firstRow) == highlight && System.currentTimeMillis() < expires) {
                g.renderOutline(x - 1, y - 1, 18, 18, 0xFF51FF40);
            }
        }

        BatchSelect.renderOverlay(s, g);
        Rails.draw(s, g, e.getMouseX(), e.getMouseY());
        toolbar(s, e.getMouseX(), e.getMouseY(), g);

        if (seen != Pages.revision) {
            seen = Pages.revision;
            if (!Pages.notice.equals("page") && !Pages.notice.equals("saved")) {
                displayUntil = Util.getMillis() + 3200L;
            } else {
                displayUntil = 0L;
            }
        }
        if (displayUntil > Util.getMillis()) {
            g.drawCenteredString(
                Minecraft.getInstance().font, Pages.notice, s.width / 2, 4,
                Pages.notice.startsWith("已移至") ? 0x84FF65 : 0xFFFF80
            );
        }
    }

    static void search(AbstractContainerScreen<?> s) {
        Pages.hits = new ArrayList<>();
        send(s, "find", 0);
        Minecraft.getInstance().setScreen(new Search(s));
    }

    @SubscribeEvent
    public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> s)) return;
        if (!Client.visible(s) && !chest(s)) return;

        Slot slot = s.getSlotUnderMouse();
        String op = toolbar(s, e.getMouseX(), e.getMouseY(), null);
        if (!op.isEmpty()) {
            e.setCanceled(true);
            Client.captured = e.getButton();
            if (e.getButton() != 0 || !s.getMenu().getCarried().isEmpty()) return;

            if ((op.equals("dump") || op.equals("take")) && (!op.equals(confirm) || Util.getMillis() > until)) {
                confirm = op;
                until = Util.getMillis() + 2500L;
                return;
            }
            confirm = "";
            if (op.equals("mode")) {
                choosing = true;
                lockMode = false;
                return;
            }
            choosing = false;
            if (op.equals("lockMode")) {
                lockMode = !lockMode;
                if (lockMode) BatchSelect.resetAll();
                return;
            }
            lockMode = false;
            if (op.equals("batch")) {
                BatchSelect.toggleMode();
                return;
            }
            if (op.equals("settings")) {
                Minecraft.getInstance().setScreen(new PageSettings(s));
            } else if (op.equals("find")) {
                search(s);
            } else if (op.startsWith("o")) {
                send(s, "mode", op.charAt(1) - '0');
            } else if (!op.equals("back")) {
                send(s, op, 0);
            }
            return;
        }

        confirm = "";
        if (choosing) {
            choosing = false;
            e.setCanceled(true);
            return;
        }
        if (!s.getMenu().getCarried().isEmpty()) return;
        if (lockMode && e.getButton() == 0 && main(slot)) {
            send(s, "lock", slot.getSlotIndex());
            e.setCanceled(true);
            return;
        }
        if (shortcut(s, InputConstants.Type.MOUSE.getOrCreate(e.getButton()))) {
            e.setCanceled(true);
        }
    }

    static boolean shortcut(AbstractContainerScreen<?> s, InputConstants.Key key) {
        Slot slot = s.getSlotUnderMouse();
        if (Rails.busy()) return false;
        if (Keys.FIND.isActiveAndMatches(key) && Client.visible(s)) {
            search(s);
        } else if (Keys.ALL.isActiveAndMatches(key) && main(slot)) {
            send(s, "all", 0);
        } else if (Keys.SORT.isActiveAndMatches(key) && slot != null) {
            if (s instanceof CreativeModeInventoryScreen && key.equals(InputConstants.Type.MOUSE.getOrCreate(2))) return false;
            if (main(slot)) {
                send(s, "sort", 0);
            } else if (chest(s) && Minecraft.getInstance().player != null
                    && slot.container != Minecraft.getInstance().player.getInventory()) {
                send(s, "box", 0);
            } else {
                return false;
            }
        } else {
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public static void key(ScreenEvent.KeyPressed.Pre e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> s)) return;
        if (!Client.visible(s) && !chest(s)) return;
        if (BatchSelect.onKeyPressed(e.getKeyCode())) {
            e.setCanceled(true);
            return;
        }
        if (s.getMenu().getCarried().isEmpty() && shortcut(s, InputConstants.getKey(e.getKeyCode(), e.getScanCode()))) {
            e.setCanceled(true);
        }
    }

    static class Search extends Screen {
        final Screen parent;
        EditBox query;
        int x, y, offset, rows;

        Search(Screen parent) {
            super(Client.text("跨页搜索"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            this.x = (this.width - 256) / 2;
            this.y = (this.height - 212) / 2;
            this.rows = 7;
            this.query = new EditBox(this.font, this.x + 9, this.y + 21, 238, 18, this.title);
            this.query.setResponder(v -> this.offset = 0);
            addRenderableWidget(this.query);
            setInitialFocus(this.query);
            addRenderableWidget(Client.button(this.x + 8, this.y + 184, 54, "上一组",
                () -> this.offset = Math.max(0, this.offset - this.rows)));
            addRenderableWidget(Client.button(this.x + 194, this.y + 184, 54, "下一组", () -> {
                if (this.offset + this.rows < results().size()) this.offset += this.rows;
            }));
        }

        private String label(Pages.Hit h) {
            String localized = Component.translatable(h.translation()).getString();
            return localized.equals(h.name()) ? localized : (h.name() + " (" + localized + ")");
        }

        private List<Pages.Hit> results() {
            String q = this.query.getValue().trim().toLowerCase(Locale.ROOT);
            return Pages.hits.stream()
                .filter(h -> (label(h) + " " + h.id()).toLowerCase(Locale.ROOT).contains(q))
                .toList();
        }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partial) {
            renderBackground(g);
            g.fill(this.x - 1, this.y - 1, this.x + 257, this.y + 213, 0xFF191919);
            g.fill(this.x, this.y, this.x + 256, this.y + 212, 0xFFC6C6C6);
            g.drawString(this.font, "跨页搜索 · 名称或物品 ID", this.x + 9, this.y + 6, 0x404040, false);

            List<Pages.Hit> list = results();
            for (int i = 0; i < this.rows && i + this.offset < list.size(); i++) {
                Pages.Hit h = list.get(i + this.offset);
                int top = this.y + 44 + i * 19;
                boolean hover = (mx >= this.x + 8 && mx < this.x + 248 && my >= top && my < top + 19);
                g.fill(this.x + 8, top, this.x + 248, top + 18, hover ? 0xFF526680 : 0xFF777777);
                g.drawString(this.font, this.font.plainSubstrByWidth(Pages.pageName(h.page()), 38), this.x + 12, top + 5, 0xFFFFFF);
                g.drawString(this.font, this.font.plainSubstrByWidth(label(h), 157), this.x + 52, top + 5, 0xFFFFFF);
                g.drawString(this.font, "×" + h.count(), this.x + 216, top + 5, 0xF3D479);
            }
            String pageInfo = list.isEmpty()
                ? "无结果"
                : ((this.offset + 1) + "-" + Math.min(this.offset + this.rows, list.size()) + " / " + list.size());
            g.drawCenteredString(this.font, pageInfo, this.width / 2, this.y + 190, 0xFFFFFF);
            super.render(g, mx, my, partial);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int b) {
            int i = (int) ((my - this.y - 44.0D) / 19.0D);
            List<Pages.Hit> list = results();
            if (b == 0 && mx >= this.x + 8 && mx < this.x + 248 && my >= this.y + 44
                    && i >= 0 && i < this.rows && i + this.offset < list.size()) {
                Pages.Hit hit = list.get(i + this.offset);
                Tools.target = hit.page();
                Tools.highlight = hit.slot();
                Tools.expires = System.currentTimeMillis() + 4000L;
                onClose();
                Pages.NET.sendToServer(new Pages.Action("page", Tools.target, Tools.highlight, "find", 0.0D, 0));
                return true;
            }
            return super.mouseClicked(mx, my, b);
        }

        @Override
        public boolean mouseScrolled(double x, double y, double delta) {
            this.offset = Math.max(0, Math.min(Math.max(0, results().size() - this.rows), this.offset - (int) Math.signum(delta)));
            return true;
        }

        @Override
        public void onClose() {
            if (this.minecraft != null) this.minecraft.setScreen(this.parent);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
