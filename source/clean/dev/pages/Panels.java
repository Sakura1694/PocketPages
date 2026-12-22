package dev.pages;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;

final class Panels {
  static final int HEAD = 6;
  static final int ABOVE = 41;
  private static final Map<String, int[]> positions = new TreeMap<>();
  private static boolean initialized;
  private static Panels.Area drag;
  private static int dx;
  private static int dy;

  static String group(AbstractContainerScreen<?> s) {
    return s instanceof CreativeModeInventoryScreen
        ? "creative"
        : (Client.inventory(s) ? "bag" : (Tools.chest(s) ? "box" : "machine"));
  }

  static int clamp(int n, int limit) {
    return Math.max(0, Math.min(n, limit));
  }

  static Panels.Area place(AbstractContainerScreen<?> s, String part, int x, int y, int w, int h) {
    if (!initialized) {
      initialized = true;

      for (String row : Pages.POSITIONS.get()) {
        String[] fields = row.split(",");
        if (fields.length == 3) {
          try {
            positions.put(
                fields[0],
                new int[] {
                  clamp(Integer.parseInt(fields[1]), 10000),
                  clamp(Integer.parseInt(fields[2]), 10000)
                });
          } catch (NumberFormatException var10) {
          }
        }
      }
    }

    String key = group(s) + "." + part;
    int[] at = positions.get(key);
    if (at != null) {
      x = Math.round(at[0] * (s.f_96543_ - w) / 10000.0F);
      y = Math.round(at[1] * (s.f_96544_ - h) / 10000.0F);
    }

    return new Panels.Area(key, clamp(x, s.f_96543_ - w), clamp(y, s.f_96544_ - h), w, h);
  }

  static Panels.Area rail(AbstractContainerScreen<?> s, int y, int count) {
    int h = 13 + 15 * count + 7;
    return place(
        s,
        "rail",
        Math.min(s.f_96543_ - 18, s.getGuiLeft() + s.getXSize() + 1),
        clamp(y - 6 - 7, s.f_96544_ - h),
        18,
        h);
  }

  static Panels.Area cheats(AbstractContainerScreen<?> s, int y) {
    int h = 37;
    return place(
        s,
        "cheats",
        Math.min(s.f_96543_ - 18, s.getGuiLeft() + s.getXSize() + 1),
        clamp(y - 6 - 7 - h - 2, s.f_96544_ - h),
        18,
        h);
  }

  static Panels.Area tools(AbstractContainerScreen<?> s, Dock d, int count) {
    int w = d.w() * (d.top() ? count : 1);
    int x = d.x();
    return place(
        s, d.top() ? "horizontal" : "vertical", x, d.y() - 6, w, 6 + 15 * (d.top() ? 1 : count));
  }

  static Shelf shelf(AbstractContainerScreen<?> s, Shelf a) {
    Panels.Area area = place(s, "shelf", a.x() - 4, a.y() - 16, a.width() + 14, a.height() + 20);
    return new Shelf(area.x + 4, area.y + 16, a.unit(), a.columns(), a.first(), a.count());
  }

  static String header(Panels.Area area, GuiGraphics g, double x, double y) {
    if ((Boolean) Pages.LOCK_UI.get()) {
      return "";
    } else {
      boolean over = area.handle(x, y);
      if (g != null && over) {
        int l = area.x;
        int t = area.y;
        int r = l + area.w;
        int m = (l + r) / 2;
        int u = Math.min(12, area.w / 3);
        g.m_280509_(m - u, t + 2, m + u, t + 3, -3750202);
        g.m_280509_(m - u, t + 4, m + u, t + 5, -6710887);
      }

      return over ? "grab" : "";
    }
  }

  static boolean press(AbstractContainerScreen<?> s, double x, double y, int b) {
    if (!(Boolean) Pages.LOCK_UI.get() && b == 0 && s.m_6262_().m_142621_().m_41619_()) {
      boolean compact = QuickBar.compact();
      Panels.Area a = compact ? QuickBar.area(s) : Tools.bar(s).area();
      if (compact
          ? (!Screen.m_96639_() || QuickBar.draw(s, x, y, null).isEmpty())
          : !a.handle(x, y)) {
        Rails.Grid grid = Rails.grid(s);
        if (grid == null) {
          return false;
        }

        boolean coveredByShelf = grid.shelf() != null && grid.panel(x, y);
        Panels.Area cheatArea =
            !compact && Pages.cheats && Selection.active == null ? cheats(s, grid.y()) : null;
        if (!coveredByShelf && cheatArea != null && cheatArea.handle(x, y)) {
          a = cheatArea;
        } else if (QuickBar.rail()
            && !coveredByShelf
            && grid.railArea() != null
            && grid.railArea().handle(x, y)) {
          a = grid.railArea();
        } else {
          Shelf shelf = grid.shelf();
          if (shelf == null
              || x < shelf.x() - 4
              || x >= shelf.x() + shelf.width() + 4
              || y < shelf.y() - 16
              || y >= shelf.y()) {
            return false;
          }

          if (!Tools.toolbar(s, x, y, null).isEmpty()) {
            return false;
          }

          a =
              new Panels.Area(
                  group(s) + ".shelf",
                  shelf.x() - 4,
                  shelf.y() - 16,
                  shelf.width() + 14,
                  shelf.height() + 20);
        }
      }

      drag = a;
      dx = (int) x - a.x;
      dy = (int) y - a.y;
      return true;
    } else {
      return false;
    }
  }

  static boolean move(Screen s, double x, double y) {
    if (drag == null) {
      return false;
    } else {
      int w = Math.max(1, s.f_96543_ - drag.w);
      int h = Math.max(1, s.f_96544_ - drag.h);
      positions.put(
          drag.key,
          new int[] {
            Math.round(clamp((int) x - dx, w) * 10000.0F / w),
            Math.round(clamp((int) y - dy, h) * 10000.0F / h)
          });
      return true;
    }
  }

  static void resetPositions() {
    positions.clear();
    save();
  }

  static void save() {
    Pages.POSITIONS.set(
        positions.entrySet().stream()
            .map(
                e -> e.getKey() + "," + ((int[]) e.getValue())[0] + "," + ((int[]) e.getValue())[1])
            .toList());
    Pages.CLIENT_CONFIG.save();
  }

  static void release() {
    if (drag != null) {
      drag = null;
      save();
    }
  }

  record Area(String key, int x, int y, int w, int h) {
    boolean handle(double mx, double my) {
      return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + 6;
    }
  }

  static class Config extends Screen {
    final AbstractContainerScreen<?> parent;
    final PageSettings returnTo;
    boolean edit = Pages.cheats;
    boolean autoPickup = Pages.autoPickup;
    boolean lock = (Boolean) Pages.LOCK_UI.get();
    boolean skip = (Boolean) Pages.SKIP_DELETE.get();
    boolean reset;
    int x;
    int y;

    Config(AbstractContainerScreen<?> parent, PageSettings returnTo) {
      super(Client.text("分页背包配置"));
      this.parent = parent;
      this.returnTo = returnTo;
    }

    void option(int row, Supplier<String> label, Runnable action) {
      this.m_142416_(
          Button.m_253074_(
                  Client.text(label.get()),
                  b -> {
                    action.run();
                    b.m_93666_(Client.text(label.get()));
                  })
              .m_252987_(this.x + 10, this.y + 24 + row * 23, 222, 20)
              .m_253136_());
    }

    protected void m_7856_() {
      this.x = (this.f_96543_ - 242) / 2;
      this.y = (this.f_96544_ - 193) / 2;
      this.option(0, () -> "个人作弊  " + (this.edit ? "§a开" : "关"), () -> this.edit = !this.edit);
      this.option(1, () -> "锁定界面位置  " + (this.lock ? "§a开" : "关"), () -> this.lock = !this.lock);
      this.option(2, () -> "单件销毁确认  " + (!this.skip ? "§a开" : "关"), () -> this.skip = !this.skip);
      this.option(
          3, () -> "拾取方式  " + (autoPickup ? "§2按分类" : "§2当前页"), () -> autoPickup = !autoPickup);
      this.option(4, () -> this.reset ? "撤销位置重置" : "恢复所有界面位置", () -> this.reset = !this.reset);
      this.m_142416_(
          Client.button(
              this.x + 10,
              this.y + 164,
              109,
              "保存",
              () -> {
                if (this.reset) {
                  Panels.positions.clear();
                }

                Pages.SKIP_DELETE.set(this.skip);
                Pages.LOCK_UI.set(this.lock);
                Panels.save();
                if (autoPickup != Pages.autoPickup)
                  Pages.NET.sendToServer(
                      new Pages.Action(
                          "pickupMode",
                          autoPickup ? 1 : 0,
                          0,
                          "",
                          0,
                          0,
                          0,
                          Client.menuId(this.parent),
                          Pages.shown));
                if (this.edit != Pages.cheats) {
                  Pages.NET.sendToServer(
                      new Pages.Action(
                          "editing",
                          this.edit ? 1 : 0,
                          0,
                          "",
                          0.0,
                          0,
                          0,
                          Client.menuId(this.parent),
                          Pages.shown));
                }

                this.m_7379_();
              }));
      this.m_142416_(Client.button(this.x + 123, this.y + 164, 109, "取消", this::m_7379_));
    }

    public void m_88315_(GuiGraphics g, int mx, int my, float tick) {
      this.m_280273_(g);
      Ui.panel(g, this.x, this.y, 242, 193);
      g.m_280653_(this.f_96547_, this.f_96539_, this.f_96543_ / 2, this.y + 10, 16777215);
      g.m_280056_(
          this.f_96547_, "个人作弊仅影响自己，切换会清空撤回和剪贴板", this.x + 11, this.y + 151, 2441572, false);
      g.m_280056_(
          this.f_96547_,
          autoPickup ? "快捷栏满后按分类分配，再找空位" : "快捷栏满后先放当前页，满页再放其他页",
          this.x + 11,
          this.y + 139,
          3355443,
          false);

      super.m_88315_(g, mx, my, tick);
    }

    public boolean m_7043_() {
      return false;
    }

    public void m_7379_() {
      returnTo.back();
    }
  }
}
