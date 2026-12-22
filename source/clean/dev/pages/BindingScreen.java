package dev.pages;

import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** Present one optional decision after the transfer screen has processed its receipt. */
final class BindingScreen extends Screen {
  private static final Deque<PageBindings.Offer> waiting = new ArrayDeque<>();
  private final PageBindings.Offer offer;
  private final PageSettings parent;
  private final List<String> names = new ArrayList<>();
  private final Set<String> selected = new LinkedHashSet<>();
  private int x, y, offset, rows;
  private Button confirm, mode;
  private boolean byId;

  private static long lastOffer;

  static void enqueue(PageBindings.Offer message) {
    if (message.menu() == -1) {
      if (Minecraft.m_91087_().f_91080_ instanceof PanelHost host
          && host.front() instanceof PageSettings settings
          && settings.draft != null
          && settings.draft.current == message.page())
        settings.open(new BindingScreen(message, settings));
    } else if (!message.choices().isEmpty()) {
      lastOffer = Util.m_137550_();
      waiting.addLast(message);
    }
  }

  static void clear() {
    waiting.clear();
  }

  static PageBindings.Offer combine(PageBindings.Offer first, Deque<PageBindings.Offer> waiting) {
    var merged = new LinkedHashMap<String, PageBindings.Choice>();
    for (var choice : first.choices()) merged.put(choice.id(), choice);
    waiting.removeIf(
        next -> {
          if (next.menu() != first.menu() || next.page() != first.page()) return false;
          for (var choice : next.choices()) merged.putIfAbsent(choice.id(), choice);
          return true;
        });
    return new PageBindings.Offer(first.menu(), first.page(), List.copyOf(merged.values()));
  }

  static void showNext(AbstractContainerScreen<?> s) {
    if (waiting.isEmpty()
        || Selection.active != null
        || Rails.busy()
        || ShelfGestures.sweeping()
        || Util.m_137550_() - lastOffer < 180) return;
    long window = Minecraft.m_91087_().m_91268_().m_85439_();
    if (GLFW.glfwGetMouseButton(window, 0) == GLFW.GLFW_PRESS
        || GLFW.glfwGetMouseButton(window, 1) == GLFW.GLFW_PRESS) return;
    while (!waiting.isEmpty()) {
      var next = waiting.removeFirst();
      if (next.menu() == Client.menuId(s) && next.page() >= 0 && next.page() < Pages.SIZE) {
        Client.overlay(new BindingScreen(combine(next, waiting), null));
        return;
      }
    }
  }

  BindingScreen(PageBindings.Offer offer, PageSettings parent) {
    super(
        Client.text(
            parent == null
                ? "是否绑定到第 " + (offer.page() + 1) + " 页？"
                : "第 " + (offer.page() + 1) + " 页 · 物品绑定"));
    this.offer = offer;
    this.parent = parent;
    for (var choice : offer.choices()) {
      if (parent == null) selected.add(choice.id());
      String name = choice.id().split("#", 2)[0];
      try {
        if (!choice.sample().m_41619_()) name = choice.sample().m_41786_().getString();
      } catch (RuntimeException | LinkageError ignored) {
      }
      names.add(name);
    }
  }

  int height() {
    return 90 + rows * 18 + (parent == null ? 24 : 0);
  }

  void switchMode() {
    byId = !byId;
    if (byId) {
      var groups = new HashSet<String>();
      for (String id : selected) groups.add(PageBindings.broad(id));
      for (var c : offer.choices())
        if (groups.contains(PageBindings.broad(c.id()))) selected.add(c.id());
    }
    if (confirm != null) refresh();
  }

  protected void m_7856_() {
    rows = Math.min(5, names.size());
    x = (f_96543_ - 264) / 2;
    y = (f_96544_ - height()) / 2;
    int bottom = y + 60 + rows * 18;
    if (parent == null) {
      mode = m_142416_(Client.button(x + 10, bottom, 244, "", this::switchMode));
      bottom += 24;
    }
    confirm = m_142416_(Client.button(x + 10, bottom, 118, "绑定", this::save));
    m_142416_(Client.button(x + 136, bottom, 118, parent == null ? "仅转移" : "返回", this::m_7379_));
    refresh();
  }

  private void refresh() {
    if (mode != null) mode.m_93666_(Client.text(byId ? "本次绑定 · 物品 ID（点击切换）" : "本次绑定 · 精确（点击切换）"));
    confirm.f_93623_ = !selected.isEmpty();
    confirm.m_93666_(
        Client.text(
            parent != null
                ? "解除所选 (" + selected.size() + ")"
                : names.size() == 1 ? "绑定到此页" : "绑定所选 (" + selected.size() + ")"));
  }

  void save() {
    if (!selected.isEmpty())
      Pages.NET.sendToServer(
          new PageFilter.Query(
              0,
              offer.page(),
              parent == null ? (byId ? "bindId" : "bind") : "unbind",
              List.copyOf(selected)));
    m_7379_();
  }

  public void m_88315_(GuiGraphics g, int mx, int my, float tick) {
    m_280273_(g);
    Ui.panel(g, x, y, 264, height());
    g.m_280614_(f_96547_, f_96539_, x + 10, y + 10, 0x303030, false);
    g.m_280056_(
        f_96547_,
        names.isEmpty()
            ? "跨页转移物品后，可选择绑定到此页"
            : parent != null
                ? "精确规则优先于同 ID 规则"
                : byId ? "同 ID 不区分附魔和词条，其他精确规则优先" : "整理时匹配附魔和词条，忽略数量与耐久",
        x + 10,
        y + 26,
        0x404040,
        false);
    for (int row = 0; row < rows; row++) {
      int i = offset + row, top = y + 42 + row * 18;
      var choice = offer.choices().get(i);
      boolean on = selected.contains(choice.id());
      g.m_280509_(x + 10, top, x + 254, top + 17, on ? 0xff40584c : 0xff545454);
      String prev = choice.previous() < 0 ? "" : "原第 " + (choice.previous() + 1) + " 页";

      int hash = choice.id().indexOf('#');
      boolean wildcard = choice.id().endsWith("#*");
      if (wildcard) prev = "按 ID";
      else if (hash >= 0 && choice.sample().m_41619_())
        prev = "指定数据 " + choice.id().substring(hash + 1, Math.min(hash + 7, choice.id().length()));
      int width = f_96547_.m_92895_(prev);
      String text = (on ? "[x] " : "[ ] ") + names.get(i);
      if (!wildcard && !byId && hash >= 0 && !choice.sample().m_41619_()) text += " · 指定数据";
      g.m_280488_(f_96547_, f_96547_.m_92834_(text, 228 - width), x + 14, top + 4, -1);
      g.m_280488_(f_96547_, prev, x + 250 - width, top + 4, 0xfff8dd9a);
    }
    String hint =
        names.isEmpty()
            ? "暂无绑定"
            : names.size() == 1 && parent == null
                ? "仅转移会保留原设置"
                : "点击勾选 · 悬停查看"
                    + (names.size() > rows
                        ? " · 滚轮查看 " + (offset + 1) + "–" + (offset + rows) + "/" + names.size()
                        : "");
    g.m_280056_(f_96547_, hint, x + 10, y + 45 + rows * 18, 0x404040, false);
    super.m_88315_(g, mx, my, tick);
    if (mx >= x + 10 && mx < x + 254 && my >= y + 42 && my < y + 42 + rows * 18) {
      ItemStack sample = offer.choices().get(offset + (my - y - 42) / 18).sample();
      if (!sample.m_41619_()) g.m_280153_(f_96547_, sample, mx, my);
    }
  }

  public boolean m_6375_(double mx, double my, int button) {
    if (button == 0 && mx >= x + 10 && mx < x + 254 && my >= y + 42 && my < y + 42 + rows * 18) {
      String id = offer.choices().get(offset + (int) ((my - y - 42) / 18)).id();
      boolean on = !selected.contains(id);
      for (var item : offer.choices()) {
        if (byId
            ? PageBindings.broad(item.id()).equals(PageBindings.broad(id))
            : item.id().equals(id)) {
          if (on) selected.add(item.id());
          else selected.remove(item.id());
        }
      }
      refresh();
      return true;
    }
    return super.m_6375_(mx, my, button);
  }

  public boolean m_6050_(double mx, double my, double delta) {
    offset = Math.max(0, Math.min(names.size() - rows, offset - (int) Math.signum(delta)));
    return true;
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    if (parent == null) Client.dismiss(this);
    else parent.back();
  }
}
