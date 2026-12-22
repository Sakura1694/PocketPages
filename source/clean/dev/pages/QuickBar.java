package dev.pages;

import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

final class QuickBar {
  private static WeakReference<Screen> editor = new WeakReference<>(null);

  static boolean editing(Screen s) {
    return s != null && editor.get() == s;
  }

  static boolean classic() {
    return Pages.CLASSIC.get();
  }

  static boolean compact() {
    return !classic();
  }

  static boolean rail() {
    return classic();
  }

  static void reset() {
    editor.clear();
    Tools.lockMode = false;
  }

  static void toggle(Screen s) {
    boolean active = editing(s);
    reset();
    if (!active) editor = new WeakReference<>(s);
  }

  static void hub(AbstractContainerScreen<?> s, int tab) {
    Client.overlay(new Hub(s, tab));
  }

  // Nine-pixel glyphs for previous, next, multi-select, search, sort, edit, Buff, more and lock.
  private static final int[][] ICON = {
    {0, 8, 24, 56, 120, 56, 24, 8, 0},
    {},
    {0, 32, 48, 56, 60, 56, 48, 32, 0},
    {510, 258, 259, 262, 396, 472, 304, 288, 510},
    {240, 264, 264, 264, 264, 244, 10, 5, 2},
    {0, 510, 510, 0, 248, 248, 0, 96, 96},
    {6, 15, 30, 60, 120, 240, 224, 192, 0},
    {124, 40, 40, 68, 130, 257, 257, 130, 124},
    {0, 0, 0, 438, 438, 0, 0, 0, 0},
    {0, 56, 68, 68, 254, 238, 238, 254, 0}
  };

  private static boolean intersects(AbstractContainerScreen<?> s, Panels.Area a) {
    if (a.x() < s.getGuiLeft() + s.getXSize()
        && a.x() + a.w() > s.getGuiLeft()
        && a.y() < s.getGuiTop() + s.getYSize()
        && a.y() + a.h() > s.getGuiTop()) return true;
    if (Rails.open(s)) {
      var grid = Rails.grid(s);
      if (grid != null && grid.shelf() != null) {
        var shelf = grid.shelf();
        if (a.x() < shelf.x() + shelf.width() + 4
            && a.x() + a.w() > shelf.x() - 4
            && a.y() < shelf.y() + shelf.height() + 4
            && a.y() + a.h() > shelf.y() - 16) return true;
      }
    }
    for (var child : s.m_6702_())
      if (child instanceof AbstractWidget w
          && w.f_93624_
          && a.x() < w.m_252754_() + w.m_5711_()
          && a.x() + a.w() > w.m_252754_()
          && a.y() < w.m_252907_() + w.m_93694_()
          && a.y() + a.h() > w.m_252907_()) return true;
    return false;
  }

  private record Display(Panels.Area area, StripLayout layout, List<Tools.Tool> batch) {}

  private static Display display(AbstractContainerScreen<?> s) {
    boolean batch = Selection.active != null, box = Tools.chest(s);
    List<Tools.Tool> tools =
        batch
            ? (Pages.cheats
                ? (box ? Tools.batchBox : Tools.batch)
                : (box ? Tools.safeBatchBox : Tools.safeBatch))
            : List.of();
    List<Integer> ids =
        batch
            ? java.util.stream.IntStream.range(0, tools.size()).boxed().toList()
            : StripLayout.actions(StripLayout.clean(Pages.BAR_TOOLS.get()), box);
    if (batch || !Pages.MINI.get()) {
      for (int attempt = 0; attempt < 4; attempt++) {
        int side = attempt < 2 && Pages.ABOVE.get() ? 1 - attempt : attempt;
        var layout =
            StripLayout.fit(
                ids,
                batch,
                Pages.BAR_SIZE.get(),
                s.f_96543_,
                s.f_96544_,
                s.getGuiLeft(),
                s.getGuiTop(),
                s.getXSize(),
                s.getYSize(),
                s instanceof CreativeModeInventoryScreen,
                side);
        if (layout == null) continue;
        String key = batch ? "selection3" : "strip3";
        var a = Panels.place(s, key, layout.x(), layout.y(), layout.width(), layout.height());
        if (!intersects(s, a)) return new Display(a, layout, tools);
        a =
            new Panels.Area(
                Panels.group(s) + "." + key,
                layout.x(),
                layout.y(),
                layout.width(),
                layout.height());
        if (!intersects(s, a)) return new Display(a, layout, tools);
      }
    }
    for (int x : new int[] {s.getGuiLeft() - 20, s.getGuiLeft() + s.getXSize() + 2}) {
      if (x < 0 || x + 18 > s.f_96543_) continue;
      var a = Panels.place(s, "mini3", x, s.getGuiTop() + 3, 18, 16);
      if (!intersects(s, a))
        return new Display(
            a,
            new StripLayout(
                a.x(),
                a.y(),
                18,
                16,
                List.of(
                    new StripLayout.Cell(
                        batch ? tools.size() - 1 : StripLayout.MORE, 0, 0, 18, 16))),
            tools);
    }
    return null;
  }

  static Panels.Area area(AbstractContainerScreen<?> s) {
    Display d = display(s);
    return d == null ? null : d.area;
  }

  private static String label(Tools.Tool t) {
    return switch (t.op()) {
      case "side" -> Selection.active.box ? "容器" : "背包";
      case "exchange" -> Selection.active.box ? "取出" : "存入";
      default -> t.label();
    };
  }

  private static final String[] SHORT = {
    "", "", "", "", "", "", "", "", "", "全", "撤", "页", "格", "人", "序", "类", "拾", "管", "理", "箱",
    "存同类", "补货", "全存", "全取"
  };
  private static WeakReference<Screen> armedScreen = new WeakReference<>(null);
  private static int armedId = -1, armedPage;
  private static long expires;

  private static boolean armed(Screen s, int i) {
    return armedId == i
        && armedScreen.get() == s
        && armedPage == Pages.shown
        && Util.m_137550_() < expires;
  }

  static String draw(AbstractContainerScreen<?> s, double mx, double my, GuiGraphics g) {
    Display d = display(s);
    if (d == null) return "";
    var a = d.area;
    int hit = d.layout.hit(mx - a.x(), my - a.y());
    boolean batch = !d.batch.isEmpty();
    if (g != null) {
      var font = Minecraft.m_91087_().f_91062_;
      for (var c : d.layout.cells()) {
        int i = c.id(), x = a.x() + c.left(), y = a.y() + c.top(), w = c.width(), h = c.height();
        boolean active =
            batch
                ? (i == hit)
                : i == 1 && Rails.open(s)
                    || i == 6 && editing(s)
                    || i == 11 && Pages.locks == -1
                    || i == 12 && Tools.lockMode
                    || armed(s, i);
        int ink = active ? 0xffffdb68 : 0xff343434;
        g.m_280509_(x, y, x + w, y + h, 0xff252525);
        g.m_280509_(x + 1, y + 1, x + w - 1, y + h - 1, active ? 0xff404040 : 0xffffffff);
        g.m_280509_(x + 2, y + 2, x + w - 1, y + h - 1, active ? 0xffeeeeee : 0xff585858);
        g.m_280509_(
            x + 2,
            y + 2,
            x + w - 2,
            y + h - 2,
            i == hit ? 0xffaebdf8 : active ? 0xff626262 : 0xffc6c6c6);
        if (batch || i == 1 || i >= 9) {
          String title =
              batch
                  ? label(d.batch.get(i))
                  : i == 1 ? (Pages.shown + 1) + "/" + Pages.SIZE : armed(s, i) ? "确认" : SHORT[i];
          if (i == 1 && !batch && font.m_92895_(title) > w - 4) title = "" + (Pages.shown + 1);
          int len = font.m_92895_(title);
          float scale = Math.min(1f, (w - 3f) / Math.max(1, len));
          g.m_280168_().m_85836_();
          g.m_280168_()
              .m_252880_(
                  x + Math.round((w - len * scale) / 2), y + Math.round((h - 8 * scale) / 2), 0);
          g.m_280168_().m_85841_(scale, scale, 1f);
          g.m_280056_(font, title, 0, 0, batch ? 0xff303030 : ink, false);
          g.m_280168_().m_85849_();
        } else {
          int u = Math.max(9, (h - 4) * 3 / 4), left = x + (w - u) / 2, top = y + (h - u) / 2;
          int[] pixels = ICON[Tools.lockMode && i == 6 ? 9 : i];
          for (int r = 0; r < 9; r++)
            for (int k = 0; k < 9; k++) {
              boolean line = (pixels[r] & (256 >> k)) != 0;
              boolean liquid = i == StripLayout.BUFF && r >= 5 && r <= 7 && k >= 2 && k <= 6;
              if (line || liquid)
                g.m_280509_(
                    left + k * u / 9,
                    top + r * u / 9,
                    left + (k + 1) * u / 9,
                    top + (r + 1) * u / 9,
                    line ? ink : !Pages.cheats ? 0xff646464 : 0xff8132a5);
            }
        }
      }
      if (hit >= 0) {
        String tip =
            batch
                ? d.batch.get(hit).tip() + " · 已选 " + Selection.active.selected.cardinality()
                : switch (hit) {
                  case 0, 2 -> StripLayout.NAMES[hit] + " · 手持物品时右键存入";
                  case 1 ->
                      Pages.pageName(Pages.shown)
                          + (s.m_6262_().m_142621_().m_41619_()
                              ? " · 左键页面设置"
                              : s instanceof CreativeModeInventoryScreen
                                  ? " · 创造物品栏请直接放入格子"
                                  : " · 左键存入本页")
                          + (Rails.open(s) ? " / 右键收起" : " / 右键展开");
                  case 3 -> "多选 · 左键拖选，右键取消，中键选同类";
                  case 5 -> (Tools.chest(s) ? "整理容器" : "整理本页") + " · 右键设置排序";
                  case 6 -> Tools.lockMode ? "结束锁格" : editing(s) ? "结束编辑" : "编辑模式 · Alt + 右键可单次编辑";
                  case 7 -> Pages.cheats ? "Buff · 添加或移除人物效果" : "Buff · 点击前往编辑设置开启个人作弊";
                  case 8 -> "工具与设置 · Alt + 拖动可移动";
                  case 11 -> Pages.locks == -1 ? "解锁本页" : "锁定本页";
                  case 12 -> Tools.lockMode ? "结束锁格" : "切换锁格模式";
                  case 22, 23 ->
                      (armed(s, hit) ? "再次点击确认 · " : "")
                          + (hit == 23 ? "全取 · 取到所有可用背包页" : "全存 · 将本页存入容器");
                  default -> StripLayout.NAMES[hit];
                };
        g.m_280557_(font, Client.text(tip), (int) mx, (int) my);
      }
    }
    return hit < 0 ? "" : batch ? d.batch.get(hit).op() : "v3." + hit;
  }

  static void press(AbstractContainerScreen<?> s, int i, int b) {
    if (b > 1 || Rails.busy() || ShelfGestures.sweeping()) return;
    if (i != armedId) armedId = -1;
    if (i == 1 && b == 1) {
      Rails.toggle(s);
      return;
    }
    var held = s.m_6262_().m_142621_();
    if (i == 0 || i == 2) {
      int page = PageInput.advance(Pages.shown, i == 0 ? -1 : 1, Pages.SIZE);
      if (b == 0) Client.turns.choose(page, Util.m_137550_());
      else if (!held.m_41619_()
          && page != Pages.shown
          && !(s instanceof CreativeModeInventoryScreen)) Rails.deposit(s, held, page);
      return;
    }
    if (!held.m_41619_()) {
      if (i == 1 && !(s instanceof CreativeModeInventoryScreen))
        Rails.deposit(s, held, Pages.shown);
      return;
    }
    switch (i) {
      case 1 -> Client.overlay(new PageSettings(s));
      case 3 -> {
        reset();
        Selection.begin(s, -1);
      }
      case 4 -> Tools.search(s);
      case 5 -> {
        if (b == 1) hub(s, 7);
        else Tools.send(s, Tools.chest(s) ? "box" : "sort", 0);
      }
      case 6 -> {
        if (Tools.lockMode) reset();
        else toggle(s);
      }
      case StripLayout.BUFF -> {
        if (Pages.cheats) Client.overlay(new PlayerScreen(s, true));
        else hub(s, 6);
      }
      case StripLayout.MORE -> hub(s, 0);
      case 9 -> Tools.send(s, "all", 0);
      case 10 -> Tools.send(s, "undo", 0);
      case 11 -> Tools.send(s, "freeze", 0);
      case 12 -> {
        boolean old = Tools.lockMode;
        reset();
        Tools.lockMode = !old;
      }
      case 13 -> {
        if (Pages.cheats) Client.overlay(new PlayerScreen(s, false));
        else hub(s, 6);
      }
      case 14, 15, 16, 17 ->
          hub(
              s,
              switch (i) {
                case 14 -> 7;
                case 15 -> 2;
                case 16 -> 3;
                default -> 1;
              });
      case 18 -> Tools.send(s, "sort", 0);
      case 19, 20, 21, 22, 23 -> {
        if (!Tools.chest(s) || b != 0) return;
        if (i >= 22 && !armed(s, i)) {
          armedId = i;
          armedScreen = new WeakReference<>(s);
          armedPage = Pages.shown;
          expires = Util.m_137550_() + 2800L;
          return;
        }
        armedId = -1;
        Tools.send(
            s,
            switch (i) {
              case 19 -> "box";
              case 20 -> "put";
              case 21 -> "refill";
              case 22 -> "dump";
              default -> "take";
            },
            0);
      }
    }
  }
}
