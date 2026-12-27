package dev.pages;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ContainerScreenEvent.Render.Foreground;
import net.minecraftforge.client.event.RenderTooltipEvent.Pre;
import net.minecraftforge.client.event.ScreenEvent.Closing;
import net.minecraftforge.client.event.ScreenEvent.Init.Post;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;

@EventBusSubscriber(
    modid = "pocketpages",
    value = {Dist.CLIENT})
public class Tools {
  static int highlight = -1;
  static int target = -1;
  static long expires;
  private static AbstractContainerMenu cachedMenu;
  private static BoxGrid cachedGrid;
  private static int cachedCount;
  private static boolean cachedBag;
  static boolean choosing;
  static boolean lockMode;
  static boolean more;
  static int pendingMode;
  static int choosingPage;
  static String confirm = "";
  static long until;
  static int seen;
  static long displayUntil;
  static final List<Tools.Tool> orders =
      List.of(
          new Tools.Tool("o0", "分类", "按物品类型排序"),
          new Tools.Tool("o1", "模组", "按模组和注册名排序"),
          new Tools.Tool("o2", "数量", "堆叠数量从多到少"),
          new Tools.Tool("o3", "耐久", "不朽物品优先，再按剩余耐久百分比从高到低"),
          new Tools.Tool("o4", "稀有", "稀有度从高到低"),
          new Tools.Tool("normal", "普通", "从左到右紧凑排列，不预留间隔"),
          new Tools.Tool("row", "按行", "同种横向相邻，分栏对齐，空间不足时填补空隙"),
          new Tools.Tool("col", "按列", "同种纵向相邻，分区对齐，空间不足时填补空隙"),
          new Tools.Tool("applyMode", "确定", "保存并立即整理当前页"));
  static final Tools.Tool sort = new Tools.Tool("sort", "整理", "整理当前页");
  static final Tools.Tool order = new Tools.Tool("mode", "排序", "选择排序方式");
  static final Tools.Tool multi = new Tools.Tool("multi", "多选", "展开后左键拖选，右键拖动取消，中键选同类");
  static final Tools.Tool find = new Tools.Tool("find", "搜索", "搜索背包及支持的储物容器");
  static final Tools.Tool undo = new Tools.Tool("undo", "撤回", "撤回上一次操作");
  static final Tools.Tool settings = new Tools.Tool("settings", "设置", "页面设置");
  static final Tools.Tool all = new Tools.Tool("all", "全理", "按绑定和分类分配，再按每页自己的顺序和方向整理");
  static final Tools.Tool freeze = new Tools.Tool("freeze", "锁页", "切换背包页锁定");
  static final Tools.Tool lock = new Tools.Tool("lockMode", "锁格", "点击背包格或容器格切换锁定，容器锁仅本次打开有效");
  static final List<Tools.Tool> bag =
      List.of(settings, sort, all, order, freeze, lock, find, multi, undo);
  static final List<Tools.Tool> boxTools =
      List.of(
          settings,
          new Tools.Tool("box", "整理", "整理打开的容器"),
          order,
          new Tools.Tool("put", "存同类", "存入容器中已有的物品"),
          new Tools.Tool("dump", "全存", "再次点击确认存入当前页"),
          new Tools.Tool("refill", "补货", "补满本页已有堆叠"),
          new Tools.Tool("take", "全取", "再次点击确认取到所有可用页"),
          multi,
          undo,
          new Tools.Tool("more", "更多", "本页、全理、锁页、锁格和搜索"));
  static final List<Tools.Tool> extras =
      List.of(
          new Tools.Tool("sort", "本页", "整理玩家当前背包页"),
          all,
          freeze,
          lock,
          find,
          new Tools.Tool("back", "返回", "回到常用工具"));
  static final List<Tools.Tool> batch =
      List.of(
          new Tools.Tool("select", "全选", "选择当前区域的非锁定物品"),
          new Tools.Tool("invert", "反选", "反选当前区域"),
          new Tools.Tool("clear", "清空", "取消全部选择"),
          new Tools.Tool("move", "转移", "选择目标页，转移所选物品"),
          new Tools.Tool("repair", "修复", "修复所选物品"),
          new Tools.Tool("copy", "复制", "复制所选物品"),
          new Tools.Tool("cut", "剪切", "粘贴成功后才移走来源"),
          new Tools.Tool("destroy", "§c销毁", "确认后销毁所有已选格"),
          new Tools.Tool("done", "完成", "退出多选，保持展开"));
  static final List<Tools.Tool> batchBox;
  static final List<Tools.Tool> safeBatch = withoutEdits(batch);
  static final List<Tools.Tool> safeBatchBox;
  private static Screen drawn;
  private static boolean covered;

  private static void inspect(AbstractContainerScreen<?> s) {
    AbstractContainerMenu menu = s.m_6262_();
    if (menu != cachedMenu
        || cachedCount != menu.f_38839_.size()
        || cachedGrid != null
            && menu.m_38853_(cachedGrid.cells().get(0).f_40219_) != cachedGrid.cells().get(0)) {
      LocalPlayer p = Minecraft.m_91087_().f_91074_;
      cachedMenu = menu;
      cachedCount = menu.f_38839_.size();
      cachedBag = PlayerSlots.present(menu, p);
      cachedGrid = cachedBag ? BoxGrid.of(menu, p) : null;
    }
  }

  static boolean hasBag(AbstractContainerScreen<?> s) {
    inspect(s);
    return cachedBag;
  }

  static BoxGrid storage(AbstractContainerScreen<?> s) {
    if (Client.inventory(s)) {
      return null;
    } else {
      inspect(s);
      return cachedGrid;
    }
  }

  static boolean chest(AbstractContainerScreen<?> s) {
    return storage(s) != null;
  }

  @SubscribeEvent
  public static void closing(Closing e) {
    if (e.getScreen() instanceof AbstractContainerScreen) {
      cachedMenu = null;
      cachedGrid = null;
    }
  }

  static void send(AbstractContainerScreen<?> s, String op, int slot) {
    Pages.NET.sendToServer(
        new Pages.Action("manage", slot, Client.menuId(s), op, 0.0, Pages.shown));
  }

  @SubscribeEvent
  public static void init(Post e) {
    more = false;
    choosing = false;
    lockMode = false;
    confirm = "";
    seen = Pages.revision;
    displayUntil = 0L;
    if (e.getScreen() instanceof AbstractContainerScreen<?> s && !Client.inventory(s)) {
      cachedMenu = null;
      if (hasBag(s) && !ScreenRules.quiet(s)) {
        send(s, "sync", 0);
      }
    }
  }

  static List<Tools.Tool> withoutEdits(List<Tools.Tool> tools) {
    return tools.stream().filter(t -> !t.op.equals("repair") && !t.op.equals("copy")).toList();
  }

  static void tile(
      GuiGraphics g, int x, int y, int w, String label, boolean hover, boolean active) {
    if (g != null) {
      g.m_280509_(x, y, x + w, y + 15, -15461356);
      g.m_280509_(x + 1, y + 1, x + w - 1, y + 14, hover ? -1 : -4408132);
      g.m_280509_(x + 2, y + 2, x + w - 1, y + 14, -12303292);
      g.m_280509_(
          x + 2, y + 2, x + w - 2, y + 13, active ? -12363385 : (hover ? -8220503 : -9211021));
      Font font = Minecraft.m_91087_().f_91062_;
      float scale = Math.min(1.0F, (w - 2.0F) / Math.max(1, font.m_92895_(label)));
      g.m_280168_().m_85836_();
      g.m_280168_().m_252880_(x + w / 2.0F, y + 7 - 4.0F * scale, 0.0F);
      g.m_280168_().m_85841_(scale, scale, 1.0F);
      g.m_280137_(font, label, 0, 0, active ? -532602 : -1);
      g.m_280168_().m_85849_();
    }
  }

  static Tools.Bar bar(AbstractContainerScreen<?> s) {
    Selection selection = Selection.active;
    if (choosing && choosingPage != Pages.shown) {
      choosing = false;
    }

    boolean box = chest(s);
    List<Tools.Tool> tools =
        selection != null
            ? (box ? batchBox : batch)
            : (choosing ? orders : (more && box ? extras : (box ? boxTools : bag)));
    if (!Pages.cheats && selection != null) {
      tools = box ? safeBatchBox : safeBatch;
    }

    Dock dock =
        Dock.tools(
            s.f_96543_,
            s.f_96544_,
            s.getGuiLeft(),
            s.getGuiTop(),
            s.getXSize(),
            s.getYSize(),
            s instanceof CreativeModeInventoryScreen,
            box && !Rails.book(s),
            tools.size());
    return new Tools.Bar(tools, dock, Panels.tools(s, dock, tools.size()));
  }

  static String toolbar(AbstractContainerScreen<?> s, double mx, double my, GuiGraphics g) {
    if (QuickBar.compact()) return QuickBar.draw(s, mx, my, g);
    Selection selection = Selection.active;
    Tools.Bar bar = bar(s);
    List<Tools.Tool> tools = bar.items;
    Dock dock = bar.dock;
    int x = bar.area.x();
    int y = bar.area.y() + 6;
    int w = dock.w();
    Font font = Minecraft.m_91087_().f_91062_;
    String op = Panels.header(bar.area, g, mx, my);
    String tip = "";
    Rails.Grid rail = Rails.grid(s);
    if (rail != null && selection == null && Pages.cheats) {
      Panels.Area cArea = Panels.cheats(s, rail.y());
      boolean coveredByShelf = rail.shelf() != null && rail.panel(mx, my);
      if (!coveredByShelf && !Panels.header(cArea, g, mx, my).isEmpty()) {
        op = "grab";
      }

      int base = cArea.y() + 6;

      for (int i = 0; i < 2; i++) {
        int ty = base + 16 * i;
        boolean hover =
            !coveredByShelf && mx >= cArea.x() && mx < cArea.x() + 18 && my >= ty && my < ty + 15;
        tile(g, cArea.x(), ty, 18, i == 0 ? "Buff" : "人物", hover, false);
        if (hover) {
          op = i == 0 ? "effects" : "player";
          tip = i == 0 ? "Buff · 添加或移除效果" : "人物 · 编辑人物属性";
        }
      }
    }

    if (selection == null && !choosing && rail != null && chest(s)) {
      BoxGrid grid = storage(s);
      Slot first =
          grid.cells().stream()
              .filter(t -> t.m_6659_() && t.f_40221_ >= 0)
              .min(Comparator.<Slot>comparingInt(t -> t.f_40221_).thenComparingInt(t -> t.f_40220_))
              .orElse(null);
      if (first != null) {
        int row = s.getGuiTop() + first.f_40221_ - 1;
        int top = row - 12;
        boolean crowded = ModList.get().isLoaded("inventoryprofilesnext");
        int reserve =
            StorageBridge.storageMenu(s.m_6262_()) ? (crowded ? 96 : 61) : (crowded ? 54 : 0);
        int edge =
            Math.min(
                s.f_96543_ - 2, s.getGuiLeft() + first.f_40220_ - 1 + grid.width() * 18 - reserve);
        QuickSortButtons buttons = new QuickSortButtons(edge, top);
        if (top >= 1 && row < rail.y() && buttons.left(0) >= 1) {
          int mode = buttons.hit(mx, my);
          if (g != null) buttons.draw(g, mode);
          if (mode >= 0) {
            op = "chestQuick" + mode;
            tip =
                "容器 · "
                    + switch (mode) {
                      case 0 -> "普通整理";
                      case 1 -> "按行整理";
                      default -> "按列整理";
                    };
          }
        }
      }
    }

    for (Tools.Tool t : tools) {
      boolean overx;
      boolean armed;
      boolean frozen;
      boolean marking;
      boolean var46;
      label259:
      {
        label258:
        {
          overx = mx >= x && mx < x + w && my >= y && my < y + 15;
          armed = t.op.equals(confirm) && Util.m_137550_() < until;
          frozen = t.op.equals("freeze") && Pages.locks == -1;
          marking = t.op.equals("lockMode") && lockMode;
          if (choosing) {
            if (t.op.equals("o" + SortOrder.key(pendingMode))) {
              break label258;
            }
            if (t.op.equals(
                switch (SortOrder.layout(pendingMode)) {
                  case 5 -> "col";
                  case 10 -> "row";
                  default -> "normal";
                })) {
              break label258;
            }
          }

          var46 = false;
          break label259;
        }

        var46 = true;
      }

      boolean selected = var46;
      String caption = armed ? "确认" : (frozen ? "解页" : (marking ? "完成" : t.label));
      if (t == settings) {
        String custom =
            Pages.shown < Pages.labels.size() ? Pages.labels.get(Pages.shown).name() : "";
        caption =
            custom.isEmpty() ? Pages.shown + 1 + "/" + Pages.SIZE : font.m_92834_(custom, w - 3);
      }

      if (selection != null) {
        if (t.op.equals("exchange")) {
          caption = selection.box ? "取出" : "存入";
        }

        if (t.op.equals("side")) {
          caption = selection.box ? "容器" : "背包";
        }
      }

      tile(g, x, y, w, caption, overx, armed || frozen || marking || selected);
      if (overx) {
        op = t.op;
        tip =
            t == settings
                ? Pages.pageName(Pages.shown) + " · " + Organize.summary(Pages.rule) + " · 页面设置"
                : (t == order
                    ? SortOrder.label(chest(s) ? Pages.boxMode : Pages.mode) + " · 点击选择顺序和方向"
                    : (t.op.equals("applyMode")
                        ? "保存 " + SortOrder.label(pendingMode) + (chest(s) ? "，立即整理容器" : "，立即整理本页")
                        : t.tip));
      }

      if (dock.top()) {
        x += w;
      } else {
        y += 15;
      }
    }

    if (g != null && !tip.isEmpty()) {
      g.m_280557_(font, Client.text(tip), (int) mx, (int) my);
    }

    return op;
  }

  static boolean main(Slot slot) {
    LocalPlayer p = Minecraft.m_91087_().f_91074_;
    return PlayerSlots.belongs(slot, p) && slot.getSlotIndex() >= 9 && slot.getSlotIndex() < 36;
  }

  @SubscribeEvent
  public static void tooltip(Pre e) {
    if (covered
        && drawn != null
        && drawn == Minecraft.m_91087_().f_91080_
        && !e.getItemStack().m_41619_()) {
      e.setCanceled(true);
    }
  }

  @SubscribeEvent
  public static void before(net.minecraftforge.client.event.ScreenEvent.Render.Pre e) {
    drawn = null;
    covered = false;
  }

  @SubscribeEvent
  public static void foreground(Foreground e) {
    AbstractContainerScreen<?> s = e.getContainerScreen();
    if (Client.navigable(s) && drawn != s) {
      drawn = s;
      int x = e.getMouseX();
      int y = e.getMouseY();
      render(s, e.getGuiGraphics(), x, y, true);
      Rails.Grid grid = Rails.grid(s);
      covered =
          grid != null && (grid.panel(x, y) || grid.track(x, y) || grid.tab(x, y) >= 0)
              || !toolbar(s, x, y, null).isEmpty();
    }
  }

  @SubscribeEvent
  public static void fallback(net.minecraftforge.client.event.ScreenEvent.Render.Post e) {
    if (e.getScreen() instanceof AbstractContainerScreen<?> s && Client.navigable(s)) {
      if (drawn != s) render(s, e.getGuiGraphics(), e.getMouseX(), e.getMouseY(), false);
      // The native cursor is drawn after Forge's Foreground event. Draw the
      // opaque shelf over it during quick craft, then only the true remainder.
      SplitPlan plan = ShelfGestures.preview(s);
      if (plan != null) {
        Rails.Grid grid = Rails.grid(s);
        if (grid != null && grid.shelf() != null) {
          GuiGraphics g = e.getGuiGraphics();
          int x = e.getMouseX(), y = e.getMouseY();
          Shelf shelf = grid.shelf();
          boolean inside =
              x >= shelf.x() + 4
                  && x <= shelf.x() + shelf.width() - 5
                  && y >= shelf.y() - 8
                  && y <= shelf.y() + shelf.height() - 5;
          g.m_280262_();
          RenderSystem.clear(256, Minecraft.f_91002_);
          Rails.overview(s, grid, g, x, y);
          g.m_280262_();
          int count = inside ? plan.remainder() : s.m_6262_().m_142621_().m_41613_();
          if (count > 0) {
            RenderSystem.clear(256, Minecraft.f_91002_);
            ItemStack cursor = s.m_6262_().m_142621_().m_255036_(count);
            g.m_280480_(cursor, x - 8, y - 8);
            g.m_280370_(Minecraft.m_91087_().f_91062_, cursor, x - 8, y - 8);
            g.m_280262_();
          }
        }
      }
    }

    drawn = null;
  }

  static void render(
      AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my, boolean translated) {
    float[] tint = RenderSystem.getShaderColor();
    float red = tint[0];
    float green = tint[1];
    float blue = tint[2];
    float alpha = tint[3];
    g.m_280262_();
    g.m_280168_().m_85836_();

    try {
      if (translated) {
        g.m_280168_().m_252880_(-s.getGuiLeft(), -s.getGuiTop(), 0.0F);
      }

      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      draw(s, g, mx, my);
    } finally {
      g.m_280262_();
      g.m_280168_().m_85849_();
      RenderSystem.setShaderColor(red, green, blue, alpha);
    }
  }

  static void draw(AbstractContainerScreen<?> s, GuiGraphics g, int mx, int my) {
    for (Slot slot : s.m_6262_().f_38839_) {
      if (main(slot)
          || PlayerSlots.belongs(slot, Minecraft.m_91087_().f_91074_)
              && slot.getSlotIndex() >= 0
              && slot.getSlotIndex() < 9
              && slot.m_6659_()) {
        int i = slot.getSlotIndex();
        int x = s.getGuiLeft() + slot.f_40220_;
        int y = s.getGuiTop() + slot.f_40221_;

        if (i >= 9 && Organize.locked(Pages.locks, i)) {
          g.m_280509_(x, y, x + 5, y + 5, -9419008);
          g.m_280509_(x + 1, y + 1, x + 4, y + 4, -11442);
        }

        if (i >= 9
            && target == Pages.shown
            && Rows.logical(i, Pages.firstRow) == highlight
            && System.currentTimeMillis() < expires) {
          g.m_280637_(x - 1, y - 1, 18, 18, -11468928);
        }
      }
    }

    if (chest(s) && Pages.boxId == Client.menuId(s)) {
      for (Slot cell : storage(s).cells()) {
        if (Pages.boxLocks.get(cell.f_40219_)) {
          int xx = s.getGuiLeft() + cell.f_40220_;
          int yx = s.getGuiTop() + cell.f_40221_;
          g.m_280509_(xx, yx, xx + 5, yx + 5, -9419008);
          g.m_280509_(xx + 1, yx + 1, xx + 4, yx + 4, -11442);
        }
      }
    }

    if (chest(s) && target == -2 && System.currentTimeMillis() < expires) {
      Slot hit = storage(s).slot(highlight);
      if (hit != null) {
        g.m_280637_(
            s.getGuiLeft() + hit.f_40220_ - 1, s.getGuiTop() + hit.f_40221_ - 1, 18, 18, -11468928);
      }
    }

    if (Selection.active != null) {
      for (Slot slotx : s.m_6262_().f_38839_) {
        int id =
            main(slotx)
                ? Rows.logical(slotx.getSlotIndex(), Pages.firstRow)
                : (PlayerSlots.belongs(slotx, Minecraft.m_91087_().f_91074_)
                        && slotx.getSlotIndex() >= 0
                        && slotx.getSlotIndex() < 9
                    ? slotx.getSlotIndex()
                    : BoxGrid.address(slotx));
        Selection.active.mark(
            g, id, s.getGuiLeft() + slotx.f_40220_ - 1, s.getGuiTop() + slotx.f_40221_ - 1, 18);
      }
    }

    g.m_280262_();
    g.m_280168_().m_85836_();

    try {
      if (Rails.open(s) || QuickBar.rail() && Client.catalogue(s))
        RenderSystem.clear(256, Minecraft.f_91002_);
      Rails.drawRail(s, g, mx, my);
      g.m_280262_();
      toolbar(s, mx, my, g);
      g.m_280262_();
      if (Rails.open(s) || QuickBar.rail() && Client.catalogue(s))
        RenderSystem.clear(256, Minecraft.f_91002_);
      if (ShelfGestures.preview(s) == null) Rails.drawOverview(s, g, mx, my);
    } finally {
      g.m_280262_();
      g.m_280168_().m_85849_();
    }

    if (seen != Pages.revision) {
      seen = Pages.revision;
      if (!Pages.notice.equals("page") && !Pages.notice.equals("saved")) {
        displayUntil = Util.m_137550_() + 3200L;
      } else {
        displayUntil = 0L;
      }
    }

    if (displayUntil > Util.m_137550_()) {
      g.m_280137_(
          Minecraft.m_91087_().f_91062_,
          Pages.notice,
          s.f_96543_ / 2,
          4,
          Pages.notice.startsWith("已") ? -8126571 : -32640);
    }
  }

  static void search(AbstractContainerScreen<?> s) {
    Pages.hits = new ArrayList<>();
    send(s, "find", 0);
    Client.overlay(new Tools.Search(s));
  }

  @SubscribeEvent
  public static void click(net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre e) {
    if (e.getScreen() instanceof AbstractContainerScreen<?> s && Client.navigable(s)) {
      Slot slot = s.getSlotUnderMouse();
      String op = toolbar(s, e.getMouseX(), e.getMouseY(), null);
      if (op.startsWith("v3.")) {
        Client.captured = e.getButton();
        e.setCanceled(true);
        QuickBar.press(s, Integer.parseInt(op.substring(3)), e.getButton());
        return;
      }
      if (op.isEmpty()) {
        confirm = "";
        if (choosing) {
          choosing = false;
        } else if (s.m_6262_().m_142621_().m_41619_()) {
          if (lockMode
              && e.getButton() == 0
              && slot != null
              && chest(s)
              && storage(s).cells().contains(slot)) {
            send(s, "lockBox", BoxGrid.address(slot));
            Client.captured = 0;
            e.setCanceled(true);
          } else if (lockMode && e.getButton() == 0 && main(slot)) {
            send(s, "lock", slot.getSlotIndex());
            e.setCanceled(true);
          } else {
            if (shortcut(s, Type.MOUSE.m_84895_(e.getButton()))) {
              e.setCanceled(true);
            }
          }
        }
      } else {
        e.setCanceled(true);
        Client.captured = e.getButton();
        if (e.getButton() == 0 && (op.equals("undo") || s.m_6262_().m_142621_().m_41619_())) {
          if (!op.equals("dump") && !op.equals("take")
              || op.equals(confirm) && Util.m_137550_() <= until) {
            confirm = "";
            if (op.startsWith("chestQuick") || op.startsWith("bagQuick")) {
              int variant = op.charAt(op.length() - 1) - '0';
              send(
                  s,
                  op.startsWith("chest") ? "boxMode" : "mode",
                  SortOrder.withLayout(op.startsWith("chest") ? Pages.boxMode : Pages.mode, variant == 1 ? 10 : (variant == 2 ? 5 : 0)));
            } else if (op.equals("more")) {
              more = true;
            } else if (op.equals("back")) {
              lockMode = false;
              more = false;
            } else if (op.equals("mode")) {
              choosing = true;
              choosingPage = Pages.shown;
              pendingMode = SortOrder.normalize(chest(s) ? Pages.boxMode : Pages.mode);
              lockMode = false;
            } else {
              if (choosing) {
                if (op.startsWith("o")) {
                  pendingMode = SortOrder.withKey(pendingMode, op.charAt(1) - '0');
                  return;
                }

                if (op.equals("row") || op.equals("col") || op.equals("normal")) {
                  pendingMode =
                      SortOrder.withLayout(
                          pendingMode, op.equals("col") ? 5 : (op.equals("row") ? 10 : 0));
                  return;
                }

                if (op.equals("applyMode")) {
                  choosing = false;
                  send(s, chest(s) ? "boxMode" : "mode", pendingMode);
                  return;
                }
              }

              choosing = false;
              if (op.equals("lockMode")) {
                lockMode = !lockMode;
              } else {
                lockMode = false;
                if (op.equals("effects") || op.equals("player")) {
                  Client.overlay(new PlayerScreen(s, op.equals("effects")));
                } else if (op.equals("settings")) {
                  Client.overlay(new PageSettings(s));
                } else if (op.equals("multi")) {
                  Selection.begin(s, -1);
                } else if (op.equals("find")) {
                  search(s);
                } else {
                  send(s, op, 0);
                }
              }
            }
          } else {
            confirm = op;
            until = Util.m_137550_() + 2500L;
          }
        }
      }
    }
  }

  static boolean shortcut(AbstractContainerScreen<?> s, Key key) {
    Slot slot = s.getSlotUnderMouse();
    if (Rails.busy()) {
      return false;
    } else {
      if (Keys.HUB.isActiveAndMatches(key)) QuickBar.hub(s, 0);
      else if (Keys.EDIT.isActiveAndMatches(key)) QuickBar.toggle(s);
      else if (Keys.EXPAND.isActiveAndMatches(key)) Rails.toggle(s);
      else if (Keys.FIND.isActiveAndMatches(key) && Client.navigable(s)) {
        search(s);
      } else if (Keys.ALL.isActiveAndMatches(key) && main(slot)) {
        send(s, "all", 0);
      } else {
        if (!Keys.SORT.isActiveAndMatches(key) || slot == null) {
          return false;
        }

        if (s instanceof CreativeModeInventoryScreen && key.equals(Type.MOUSE.m_84895_(2))) {
          return false;
        }

        if (main(slot)) {
          send(s, "sort", 0);
        } else {
          if (!chest(s) || !storage(s).cells().contains(slot)) {
            return false;
          }

          send(s, "box", 0);
        }
      }

      return true;
    }
  }

  // Text is delivered by charTyped. Route editing keys once, before other GUI bindings.
  @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
  public static void textKey(net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre e) {
    if (e.getScreen() instanceof Search s && s.captures(e.getKeyCode())) {
      s.query.m_7933_(e.getKeyCode(), e.getScanCode(), e.getModifiers());
      e.setCanceled(true);
    }
  }

  @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
  public static void textRelease(net.minecraftforge.client.event.ScreenEvent.KeyReleased.Pre e) {
    if (e.getScreen() instanceof Search s && s.captures(e.getKeyCode())) e.setCanceled(true);
  }

  @SubscribeEvent
  public static void key(net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre e) {
    if (e.getScreen() instanceof AbstractContainerScreen<?> menu
        && !(menu.m_7222_() instanceof net.minecraft.client.gui.components.EditBox)
        && menu.m_6262_().m_142621_().m_41619_()
        && ScreenRules.quiet(menu)
        && hasBag(menu)
        && Keys.HUB.isActiveAndMatches(InputConstants.m_84827_(e.getKeyCode(), e.getScanCode()))) {
      ScreenRules.toggle(menu);
      QuickBar.hub(menu, 4);
      e.setCanceled(true);
      return;
    }
    if (e.getKeyCode() == 256
        && e.getScreen() instanceof AbstractContainerScreen<?> parent
        && Selection.active == null
        && (QuickBar.editing(parent) || lockMode)) {
      QuickBar.reset();
      e.setCanceled(true);
      return;
    }
    if (Selection.active != null && e.getScreen() == Selection.active.parent) {
      if (e.getKeyCode() == 256) {
        Selection.active.tool("done");
      }

      e.setCanceled(true);
    } else {
      if (e.getScreen() instanceof AbstractContainerScreen<?> s
          && Client.navigable(s)
          && !(s.m_7222_() instanceof net.minecraft.client.gui.components.EditBox)
          && s.m_6262_().m_142621_().m_41619_()
          && shortcut(s, InputConstants.m_84827_(e.getKeyCode(), e.getScanCode()))) {
        e.setCanceled(true);
      }
    }
  }

  static {
    ArrayList<Tools.Tool> items = new ArrayList<>(batch);
    items.add(0, new Tools.Tool("side", "区域", "清空选择并切换背包或容器"));
    items.add(5, new Tools.Tool("exchange", "存取", "在本页和当前容器之间移动所选物品"));
    batchBox = List.copyOf(items);
    safeBatchBox = withoutEdits(batchBox);
  }

  record Bar(List<Tools.Tool> items, Dock dock, Panels.Area area) {}

  static class Search extends Screen {
    final Screen parent;
    EditBox query;
    int x;
    int y;
    int offset;
    int rows;
    String lastQuery;
    int indexed;
    List<Pages.Hit> previous;
    List<Pages.Hit> filtered;

    Search(Screen parent) {
      super(Client.text("跨页搜索"));
      this.parent = parent;
    }

    protected void m_7856_() {
      this.x = (this.f_96543_ - 256) / 2;
      this.y = (this.f_96544_ - 212) / 2;
      this.rows = 7;
      this.query = new EditBox(this.f_96547_, this.x + 9, this.y + 21, 238, 18, this.f_96539_);
      this.query.m_94151_(v -> this.offset = 0);
      this.m_142416_(this.query);
      this.m_264313_(this.query);
      this.m_142416_(
          Client.button(
              this.x + 8,
              this.y + 184,
              54,
              "上一组",
              () -> this.offset = Math.max(0, this.offset - this.rows)));
      this.m_142416_(
          Client.button(
              this.x + 194,
              this.y + 184,
              54,
              "下一组",
              () -> {
                if (this.offset + this.rows < this.results().size()) {
                  this.offset = this.offset + this.rows;
                }
              }));
    }

    boolean captures(int key) {
      return query != null
          && m_7222_() == query
          && (key >= 32 && key <= 96
              || key == 161
              || key == 162
              || key >= 259 && key <= 269
              || key >= 320 && key <= 336);
    }

    private record Ranked(Pages.Hit hit, int score) {}

    static List<Pages.Hit> sorted(List<Pages.Hit> hits, String q) {
      if (q.isEmpty()) return hits;
      return hits.stream()
          .map(
              h -> {
                String local = Component.m_237115_(h.translation()).getString();
                if (local.equals(h.translation())) local = h.name();
                return new Ranked(h, Pinyin.relevance(h.name(), local, h.id(), q));
              })
          .filter(r -> r.score() != Pinyin.MISS)
          .sorted(Comparator.comparingInt(Ranked::score))
          .map(Ranked::hit)
          .toList();
    }

    String label(Pages.Hit h) {
      String localized = Component.m_237115_(h.translation()).getString();
      return localized.equals(h.name()) || localized.equals(h.translation())
          ? h.name()
          : localized + " " + h.name();
    }

    List<Pages.Hit> results() {
      String q = this.query.m_94155_().trim().toLowerCase(Locale.ROOT);
      if (Pages.hits != this.previous
          || this.indexed != Pages.hits.size()
          || !q.equals(this.lastQuery)) {
        this.previous = Pages.hits;
        this.indexed = Pages.hits.size();
        this.lastQuery = q;
        this.filtered = sorted(Pages.hits, q);
      }

      return this.filtered;
    }

    public void m_88315_(GuiGraphics g, int mx, int my, float partial) {
      this.m_280273_(g);
      g.m_280509_(this.x - 1, this.y - 1, this.x + 257, this.y + 213, -15132391);
      g.m_280509_(this.x, this.y, this.x + 256, this.y + 212, -3750202);
      g.m_280056_(this.f_96547_, "跨页搜索 · 名称、拼音、首字母或 ID", this.x + 9, this.y + 6, 4210752, false);
      List<Pages.Hit> list = this.results();

      for (int i = 0; i < this.rows && i + this.offset < list.size(); i++) {
        Pages.Hit h = list.get(i + this.offset);
        int top = this.y + 44 + i * 19;
        boolean hover = mx >= this.x + 8 && mx < this.x + 248 && my >= top && my < top + 19;
        g.m_280509_(this.x + 8, top, this.x + 248, top + 18, hover ? -11376000 : -8947849);
        g.m_280488_(
            this.f_96547_,
            this.f_96547_.m_92834_(h.page() == -2 ? "容器" : Pages.pageName(h.page()), 38),
            this.x + 12,
            top + 5,
            16777215);
        g.m_280488_(
            this.f_96547_,
            this.f_96547_.m_92834_(this.label(h), 157),
            this.x + 52,
            top + 5,
            16777215);
        g.m_280488_(
            this.f_96547_,
            "×" + (h.count().length() > 4 ? "999+" : h.count()),
            this.x + 216,
            top + 5,
            -797575);
      }

      g.m_280137_(
          this.f_96547_,
          list.isEmpty()
              ? "无结果"
              : this.offset
                  + 1
                  + "–"
                  + Math.min(this.offset + this.rows, list.size())
                  + " / "
                  + list.size(),
          this.f_96543_ / 2,
          this.y + 190,
          16777215);
      super.m_88315_(g, mx, my, partial);
    }

    public boolean m_6375_(double mx, double my, int b) {
      int i = (int) ((my - this.y - 44.0) / 19.0);
      List<Pages.Hit> list = this.results();
      if (b == 0
          && mx >= this.x + 8
          && mx < this.x + 248
          && my >= this.y + 44
          && i < this.rows
          && i + this.offset < list.size()) {
        Pages.Hit hit = list.get(i + this.offset);
        Tools.target = hit.page();
        Tools.highlight = hit.slot();
        Tools.expires = System.currentTimeMillis() + 4000L;
        this.m_7379_();
        if (Tools.target >= 0) {
          Pages.NET.sendToServer(
              new Pages.Action(
                  "page",
                  Tools.target,
                  Tools.highlight,
                  "find",
                  Client.menuId((AbstractContainerScreen<?>) this.parent),
                  0));
        }

        return true;
      } else {
        return super.m_6375_(mx, my, b);
      }
    }

    public boolean m_6050_(double x, double y, double delta) {
      this.offset =
          Math.max(
              0,
              Math.min(
                  Math.max(0, this.results().size() - this.rows),
                  this.offset - (int) Math.signum(delta)));
      return true;
    }

    public void m_7379_() {
      Client.dismiss(this);
    }

    public boolean m_7043_() {
      return false;
    }
  }

  record Tool(String op, String label, String tip) {}
}
