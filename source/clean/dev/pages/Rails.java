package dev.pages;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class Rails {
  static final PageInput vertical = new PageInput();
  static double grab = -1.0;
  private static Screen owner;
  private static int queuedButton = -1;
  private static ItemStack queuedCursor = ItemStack.f_41583_;
  private static int observed = -1;
  private static int serial;
  private static int requested = -1;
  private static long refreshAfter;
  private static int pending = -1;
  private static int sending;
  private static int inspectToken;
  private static int inspectX;
  private static int inspectY;
  private static long inspectDeadline;
  private static AbstractContainerScreen<?> inspecting;
  private static long sendDeadline;

  static void receive(Pages.Detail info) {
    Minecraft mc = Minecraft.m_91087_();
    if (info.page() == Pages.shown) {
      if (mc.f_91080_ instanceof ItemEditorScreen editor
          && editor.index == 64 + info.cell()
          && editor.menu() == info.menu()
          && editor.lastToken == info.token()) {
        editor.detail = info;
      } else {
        AbstractContainerScreen<?> s = inspecting;
        if (s != null
            && mc.f_91080_ == s
            && info.token() == inspectToken
            && Client.menuId(s) == info.menu()) {
          inspecting = null;
          if (s.m_6262_().m_142621_().m_41619_()
              && (!info.item().m_41619_() || Pages.clipboard != 0)) {
            ItemEditorScreen editor =
                new ItemEditorScreen(
                    s, 64 + info.cell(), info.item().m_41777_(), inspectX, inspectY);
            editor.detail = info;
            Client.overlay(editor);
          }
        }
      }
    }
  }

  static void reset() {
    inspecting = null;
    vertical.clear();
    grab = -1.0;
    pending = -1;
    queuedButton = -1;
    queuedCursor = ItemStack.f_41583_;
  }

  static void refresh() {
    observed = -1;
    refreshAfter = 0L;
  }

  static void close() {
    Selection.active = null;
    if (owner != null) {
      owner = null;
      requested = -1;
      Arrays.fill(Pages.preview, null);
    }
  }

  static void init(Screen screen) {
    reset();
    sending = 0;
    if (screen instanceof AbstractContainerScreen && screen != owner) {
      close();
    }

    if (screen == owner) {
      refresh();
    }
  }

  static boolean busy() {
    return inspecting != null
        || sending != 0
        || Client.turns.waiting(Pages.shown)
        || vertical.waiting(Pages.firstRow);
  }

  static boolean book(AbstractContainerScreen<?> s) {
    return s instanceof RecipeUpdateListener inv && inv.m_5564_().m_100385_();
  }

  static boolean open(AbstractContainerScreen<?> s) {
    return s == owner && !book(s);
  }

  static void toggle(AbstractContainerScreen<?> s) {
    if (open(s)) {
      close();
    } else {
      if (s instanceof RecipeUpdateListener inv && book(s)) {
        inv.m_5564_().m_100384_();
        s.m_6575_(Minecraft.m_91087_(), s.f_96543_, s.f_96544_);
      }

      owner = s;
      requested = -1;
      refreshAfter = 0L;
    }
  }

  static void tick(AbstractContainerScreen<?> s) {
    if (Selection.active != null) {
      Selection.active.tick(s);
    }

    long now = Util.m_137550_();
    if (inspecting != null && now > inspectDeadline) {
      inspecting = null;
      Selection.message("读取失败，请重新选择");
    }

    if (sending != 0) {
      if (Pages.receipt != null && Pages.receipt.token() == sending) {
        if (!Pages.receipt.error().isEmpty()) {
          Pages.notice = Pages.receipt.error();
          Pages.revision++;
        }

        sending = 0;
      } else {
        if (now <= sendDeadline) {
          return;
        }

        sending = 0;
        Pages.notice = "转移超时，请核对手中物品";
        Pages.revision++;
      }
    }

    int page = Client.turns.flush(Pages.shown, now);
    if (page >= 0) {
      Pages.NET.sendToServer(new Pages.Action("page", page, 0, "", Client.menuId(s), Pages.shown));
    }

    int next = vertical.flush(Pages.firstRow, now);
    if (next >= 0) {
      if (open(s) && requested == Pages.shown) {
        rememberWindow();
      }

      Pages.NET.sendToServer(new Pages.Action("row", next, 0, "", Client.menuId(s), Pages.shown));
    }

    if (!busy() && pending >= 0) {
      int i = Rows.physical(pending, Pages.firstRow);
      pending = -1;
      if (queuedButton >= 0) {
        int button = queuedButton;
        queuedButton = -1;
        if (i >= 0
            && Tools.target == Pages.shown
            && open(s)
            && ItemStack.m_41728_(queuedCursor, s.m_6262_().m_142621_())) {
          inventoryClick(s, i, button);
        }

        queuedCursor = ItemStack.f_41583_;
        return;
      }
    }

    if (open(s)
        && Pages.rows > 3
        && !busy()
        && (requested != Pages.shown || observed != Pages.indexVersion && now >= refreshAfter)) {
      if (requested != Pages.shown) {
        serial++;
        requested = Pages.shown;
      }

      observed = Pages.indexVersion;
      refreshAfter = now + 200L;
      Pages.NET.sendToServer(
          new Pages.Action("preview", serial, 0, "", Client.menuId(s), Pages.shown));
    }
  }

  static void rememberWindow() {
    LocalPlayer player = Minecraft.m_91087_().f_91074_;
    if (player != null) {
      for (int r = 0; r < 3; r++) {
        ItemStack[] items = new ItemStack[9];
        String[] counts = new String[9];
        int mask = 0;

        for (int c = 0; c < 9; c++) {
          int i = 9 + r * 9 + c;
          items[c] = player.m_150109_().m_8020_(i).m_41777_();
          counts[c] = Integer.toString(items[c].m_41613_());
          if (Organize.locked(Pages.locks, i)) {
            mask |= 1 << c;
          }
        }

        Pages.preview[Pages.firstRow + r] =
            new Pages.Preview(Pages.shown, serial, Pages.firstRow + r, items, counts, mask, null);
      }
    }
  }

  static Pages.Preview previewRow(int row) {
    Pages.Preview data = Pages.preview[row];
    return requested == Pages.shown
            && data != null
            && data.page() == Pages.shown
            && data.serial() == serial
        ? data
        : null;
  }

  record Cell(ItemStack item, boolean locked, int check) {}

  static Cell cellData(int id) {
    if (id < 9 || id >= Rows.end(Pages.rows)) return null;
    int slot = Rows.physical(id, Pages.firstRow);
    if (slot >= 0) {
      LocalPlayer p = Minecraft.m_91087_().f_91074_;
      if (p == null) return null;
      ItemStack at = p.m_150109_().m_8020_(slot);
      return new Cell(at, Organize.locked(Pages.locks, slot), Pages.fingerprint(at));
    }
    Pages.Preview row = previewRow(id / 9 - 1);
    if (row == null) return null;
    int c = id % 9;
    ItemStack at = row.items()[c];
    return new Cell(
        at,
        (row.locked() & (1 << c)) != 0,
        row.checks() == null ? Pages.fingerprint(at) : row.checks()[c]);
  }

  static Rails.Grid grid(AbstractContainerScreen<?> s) {
    if (Client.catalogue(s) && !open(s) && !QuickBar.rail()) return null;
    int tabs = Math.min(Pages.SIZE, 5);
    int start = Math.max(0, Math.min(Pages.SIZE - tabs, Pages.shown - 2));
    int side = QuickBar.rail() && Dock.side(s.getGuiLeft(), s.f_96544_, Tools.chest(s)) ? 32 : 0;
    Shelf panel =
        !open(s) && !Client.catalogue(s)
            ? null
            : Shelf.layout(
                s.f_96543_, s.f_96544_, s.getGuiLeft() - side, Pages.firstRow, Pages.rows, open(s));
    if (panel != null) {
      panel = Panels.shelf(s, panel);
    }

    if (Client.catalogue(s)) {
      Panels.Area a = Panels.rail(s, s.getGuiTop() + 54, tabs);
      return new Rails.Grid(
          panel.trackX() - 163, panel.trackY(), a.x(), a.y() + 6 + 7, start, tabs, panel, a);
    } else {
      for (Slot slot : s.m_6262_().f_38839_) {
        if (Tools.main(slot) && slot.m_6659_() && slot.getSlotIndex() == 9) {
          int x = s.getGuiLeft() + slot.f_40220_ - 1;
          int y = s.getGuiTop() + slot.f_40221_ - 1;
          Panels.Area a = Panels.rail(s, y, tabs);
          return new Rails.Grid(x, y, a.x(), a.y() + 6 + 7, start, tabs, panel, a);
        }
      }

      return null;
    }
  }

  static boolean scroll(AbstractContainerScreen<?> s, double x, double y, double delta) {
    Rails.Grid g = grid(s);
    if (QuickBar.compact() && !QuickBar.draw(s, x, y, null).isEmpty()) {
      if (sending == 0 && !vertical.waiting(Pages.firstRow))
        Client.turns.wheel(delta, Util.m_137550_(), Pages.shown, Pages.SIZE);
      return true;
    }
    if (g == null) {
      return false;
    } else if (sending != 0) {
      return true;
    } else if (g.tab(x, y) >= 0) {
      if (!vertical.waiting(Pages.firstRow)) {
        Client.turns.wheel(delta, Util.m_137550_(), Pages.shown, Pages.SIZE);
      }

      return true;
    } else if ((Client.catalogue(s) || !g.main(x, y) || !Pages.BAG_WHEEL.get())
        && !g.panel(x, y)
        && !g.track(x, y)) {
      return open(s) && g.panel(x, y);
    } else if (Pages.rows <= 3) {
      return g.panel(x, y);
    } else {
      if (!Client.turns.waiting(Pages.shown)) {
        vertical.wheel(delta, Util.m_137550_(), Pages.firstRow, Pages.rows - 2, false);
      }

      return true;
    }
  }

  static boolean drag(AbstractContainerScreen<?> s, double y) {
    Rails.Grid g = grid(s);
    if (!(grab < 0.0) && g != null) {
      vertical.choose(Rows.fromHandle(y - g.y - grab, Pages.rows), Util.m_137550_());
      return true;
    } else {
      return false;
    }
  }

  static void inventoryClick(AbstractContainerScreen<?> s, int index, int button) {
    Minecraft mc = Minecraft.m_91087_();
    LocalPlayer player = mc.f_91074_;
    if (player != null && mc.f_91072_ != null && index >= 9 && index < 36) {
      ClickType type = button == 2 ? ClickType.QUICK_MOVE : ClickType.PICKUP;
      int b = button == 2 ? 0 : button;
      if (s instanceof CreativeModeInventoryScreen) {
        if (player.m_7500_()) {
          player.f_36095_.m_150399_(index, b, type, player);
          player.f_36095_.m_38946_();
        }
      } else {
        for (Slot slot : s.m_6262_().f_38839_) {
          if (Tools.main(slot) && slot.m_6659_() && slot.getSlotIndex() == index) {
            mc.f_91072_.m_171799_(s.m_6262_().f_38840_, slot.f_40219_, b, type, player);
            return;
          }
        }
      }
    }
  }

  static boolean dropOnShelf(AbstractContainerScreen<?> s, double x, double y) {
    Rails.Grid g = grid(s);
    return g != null && g.shelf != null && g.cell(x, y) >= 9 && click(s, x, y, 0);
  }

  static void shelfClick(AbstractContainerScreen<?> s, int id, int b, int mx, int my) {
    ItemStack cursor = s.m_6262_().m_142621_();
    int index = Rows.physical(id, Pages.firstRow);
    boolean lock = b == 0 && Tools.lockMode && cursor.m_41619_();
    if (!lock && b == 0 && Screen.m_96638_() && cursor.m_41619_()) {
      b = 2;
    }

    boolean edit =
        b == 1
            && cursor.m_41619_()
            && !Screen.m_96638_()
            && (QuickBar.editing(s) || Screen.m_96639_());
    if (edit) {
      inspecting = s;
      inspectX = mx;
      inspectY = my;
      inspectDeadline = Util.m_137550_() + 4000L;
      Pages.NET.sendToServer(
          new Pages.Action("inspect", id, --inspectToken, "", Client.menuId(s), Pages.shown));
    } else if (lock) {
      Tools.send(s, "lockCell", id);
    } else {
      if (index < 0) {
        Tools.target = Pages.shown;
        Tools.highlight = id;
        Tools.expires = System.currentTimeMillis() + 4000L;
        pending = id;
        queuedButton = b;
        queuedCursor = cursor.m_41777_();
        vertical.choose(Rows.center(id, Pages.rows), Util.m_137550_());
      } else {
        inventoryClick(s, index, b);
      }
    }
  }

  static void deposit(AbstractContainerScreen<?> s, ItemStack held, int tab) {
    sending = MoveScreen.send(Client.menuId(s), Pages.shown, Pages.firstRow, -1, held, tab);
    sendDeadline = Util.m_137550_() + 5000L;
  }

  static boolean click(AbstractContainerScreen<?> s, double x, double y, int b) {
    Rails.Grid g = grid(s);
    if (g == null) {
      return false;
    } else {
      boolean free = !busy();
      ItemStack held = s.m_6262_().m_142621_();
      int tab = g.tab(x, y);
      if (tab >= 0) {
        if (free && b == 0) {
          Client.turns.choose(tab, Util.m_137550_());
        }

        if (free && b == 1 && held.m_41619_()) {
          if (tab == Pages.shown || !open(s)) {
            toggle(s);
          }

          if (tab != Pages.shown) {
            Client.turns.choose(tab, Util.m_137550_());
          }
        }

        if (free && b == 1 && !held.m_41619_() && !(s instanceof CreativeModeInventoryScreen)) {
          deposit(s, held, tab);
        }

        return true;
      } else if (g.track(x, y)) {
        if (free && b == 0 && Pages.rows > 3) {
          double at = y - g.y - Rows.handle(Pages.firstRow, Pages.rows);
          grab = at >= 0.0 && at < Rows.thumb(Pages.rows) ? at : Rows.thumb(Pages.rows) / 2.0;
          drag(s, y);
        }

        return true;
      } else if (g.shelf != null && g.panel(x, y)) {
        int id = g.cell(x, y);
        if (free && id >= 9 && (b == 0 || b == 1)) {
          shelfClick(s, id, b, (int) x, (int) y);
        }

        if (free
            && id >= 9
            && b == 2
            && held.m_41619_()
            && !(s instanceof CreativeModeInventoryScreen)) {
          Tools.send(s, Screen.m_96638_() ? "all" : "sort", 0);
        }

        return true;
      } else {
        return false;
      }
    }
  }

  static void drawRail(AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my) {
    Rails.Grid a = grid(s);
    if (a != null) {
      Font font = Minecraft.m_91087_().f_91062_;
      boolean coveredByShelf = a.shelf != null && a.panel(mx, my);
      int tab = coveredByShelf ? -1 : a.tab(mx, my);
      String tip = "";
      if (QuickBar.rail()) {
        if (!coveredByShelf && a.railArea() != null) {
          Panels.header(a.railArea(), g, mx, my);
        }

        for (int line = 0; line < 4; line++) {
          int mid = a.rail + 9;
          if (a.start > 0) {
            g.m_280509_(
                mid - 1 - line,
                a.top - 6 + line,
                mid + 1 + line,
                a.top - 5 + line,
                tab == a.start - 1 ? -8313 : -1);
          }

          int bottom = a.top + 15 * a.tabs;
          if (a.start + a.tabs < Pages.SIZE) {
            g.m_280509_(
                mid - 1 - line,
                bottom + 5 - line,
                mid + 1 + line,
                bottom + 6 - line,
                tab == a.start + a.tabs ? -8313 : -1);
          }
        }

        for (int i = 0; i < a.tabs; i++) {
          int p = i + a.start;
          Tools.tile(g, a.rail, a.top + 15 * i, 18, p + 1 + "", tab == p, p == Pages.shown);
        }

        if (tab >= 0) {
          tip =
              Selection.active != null
                  ? Pages.pageName(tab) + " · 左键转移选中物品，右键退出多选"
                  : Pages.pageName(tab)
                      + (!s.m_6262_().m_142621_().m_41619_()
                              && !(s instanceof CreativeModeInventoryScreen)
                          ? " · 左键切页，右键存入手中物品"
                          : " · 左键切页，右键展开或收起");
        }
      }
      if (Pages.rows > 3 || QuickBar.classic()) {
        int x = a.x + 163;
        int y = a.y;
        int pos = vertical.target < 0 ? Pages.firstRow : Rows.clamp(vertical.target, Pages.rows);
        int top = y + Rows.handle(pos, Pages.rows);
        int h = Rows.thumb(Pages.rows);
        g.m_280509_(x, y, x + 5, y + 54, -14079703);
        g.m_280509_(x + 1, y + 1, x + 4, y + 53, -11184811);
        g.m_280509_(x + 1, top, x + 4, top + h, Pages.rows == 3 ? -7763575 : -1118482);
        g.m_280509_(
            x + 2,
            top + 1,
            x + 4,
            top + h - 1,
            (coveredByShelf || !a.track(mx, my)) && !(grab >= 0.0) ? -5526613 : -5256214);
        if (!coveredByShelf && a.track(mx, my) || grab >= 0.0) {
          tip =
              Pages.rows == 3
                  ? "共 3 行 · 在页面设置中增加行数"
                  : "第 " + (pos + 1) + "–" + (pos + 3) + " 行 / 共 " + Pages.rows + " 行";
        }
      }
      if (!tip.isEmpty()) {
        g.m_280557_(font, Client.text(tip), mx, my);
      }
    }
  }

  static void drawOverview(AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my) {
    Rails.Grid a = grid(s);
    if (a != null) {
      if (open(s) || a.shelf != null) {
        overview(s, a, g, mx, my);
      }
    }
  }

  static void overview(AbstractContainerScreen<?> s, Rails.Grid a, GuiGraphics g, int mx, int my) {
    Minecraft mc = Minecraft.m_91087_();
    if (mc.f_91074_ != null) {
      Shelf shelf = a.shelf;
      if (shelf != null) {
        int x = shelf.x();
        int y = shelf.y();
        int u = shelf.unit();
        int w = shelf.width();
        int h = shelf.height();
        int begin = shelf.first();
        int end = begin + shelf.count();
        int hover = a.cell(mx, my);
        g.m_280509_(x - 4, y - 16, x + w + 4, y + h + 4, -15658735);
        g.m_280509_(x - 3, y - 15, x + w + 3, y + h + 3, -1);
        g.m_280509_(x - 2, y - 14, x + w + 3, y + h + 3, -11184811);
        g.m_280509_(x - 2, y - 14, x + w + 2, y + h + 2, -3750202);
        String title =
            Pages.pageName(Pages.shown)
                + " · "
                + (a.shelf != null && !open(s)
                    ? Pages.firstRow + 1 + "–" + (Pages.firstRow + 3) + "/" + Pages.rows
                    : Pages.rows * 9 + " 格");
        Selection selection = Selection.active;
        if (selection != null) {
          title =
              !selection.ready
                  ? "读取中"
                  : (selection.request != 0
                      ? "处理中"
                      : "选 "
                          + selection.selected.cardinality()
                          + " · "
                          + (selection.box ? "容器" : "背包"));
        }

        g.m_280056_(mc.f_91062_, mc.f_91062_.m_92834_(title, w), x, y - 12, -13421773, false);
        ItemStack focus = ItemStack.f_41583_;
        String amount = "0";

        SplitPlan plan = ShelfGestures.preview(s);
        for (int r = begin; r < end; r++) {
          Pages.Preview data = previewRow(r);
          boolean loaded = data != null;
          for (int c = 0; c < 9; c++) {
            int id = 9 + r * 9 + c;
            int i = Rows.physical(id, Pages.firstRow);
            int left = shelf.left(id);
            int top = shelf.top(id);
            ItemStack item =
                i >= 0
                    ? mc.f_91074_.m_150109_().m_8020_(i)
                    : (loaded ? data.items()[c] : ItemStack.f_41583_);
            String count =
                i >= 0 ? Integer.toString(item.m_41613_()) : (loaded ? data.counts()[c] : "0");
            boolean locked =
                i >= 0 ? Organize.locked(Pages.locks, i) : loaded && (data.locked() & 1 << c) != 0;
            boolean ghost = plan != null && plan.contains(id);
            if (ghost) {
              item = s.m_6262_().m_142621_().m_255036_(plan.count(id));
              count = (plan.capped(id) ? "§e" : "") + plan.count(id);
            }
            Ui.slot(g, left, top, u, ghost || id == hover);
            if (!item.m_41619_()) {
              Ui.item(g, item, count, left, top, u);
            }

            if (locked) {
              g.m_280509_(left, top, left + Math.max(1, u / 4), top + Math.max(1, u / 4), -11442);
            }

            if (selection != null) {
              selection.mark(g, id, left, top, u);
            }

            if (hover == id) {
              focus = item;
            }
          }
        }

        if (open(s)) {
          int scale = 9 / shelf.columns();
          g.m_280637_(
              x - 1, y + Pages.firstRow * u * scale - 1, w + 2, 3 * u * scale + 2, -7415041);
        }

        if (!ShelfGestures.sweeping()
            && hover >= 9
            && s.m_6262_().m_142621_().m_41619_()
            && (selection == null || selection.button < 0)) {
          if (!focus.m_41619_()) {
            g.m_280153_(mc.f_91062_, focus, mx, my);
          } else {
            String help =
                selection != null
                    ? "左键拖选 · 右键取消 · 中键同类"
                    : (Tools.lockMode ? "左键切换锁定" : "空格 · 左键取放 · Alt + 右键编辑");
            g.m_280677_(mc.f_91062_, List.of(Client.text(help)), Optional.empty(), mx, my);
          }
        }
      }
    }
  }

  record Grid(
      int x, int y, int rail, int top, int start, int tabs, Shelf shelf, Panels.Area railArea) {
    int tab(double mx, double my) {
      if (!QuickBar.rail()) return -1;
      if (mx < this.rail
          || mx >= this.rail + 18
          || my < this.top - 7
          || my >= this.top + 15 * this.tabs + 7) {
        return -1;
      } else if (my < this.top) {
        return this.start > 0 ? this.start - 1 : -1;
      } else if (my >= this.top + 15 * this.tabs) {
        return this.start + this.tabs < Pages.SIZE ? this.start + this.tabs : -1;
      } else {
        return this.start + (int) (my - this.top) / 15;
      }
    }

    boolean track(double mx, double my) {
      return (Pages.rows > 3 || QuickBar.classic())
          && mx >= this.x + 162
          && mx < this.x + 168
          && my >= this.y
          && my < this.y + 54;
    }

    boolean main(double mx, double my) {
      return mx >= this.x && mx < this.x + 162 && my >= this.y && my < this.y + 54;
    }

    boolean panel(double mx, double my) {
      return this.shelf != null && this.shelf.inside(mx, my);
    }

    int cell(double mx, double my) {
      return this.shelf == null ? -1 : this.shelf.cell(mx, my);
    }
  }
}
