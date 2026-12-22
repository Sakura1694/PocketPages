package dev.pages;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

final class ToolbarEditor extends Screen {
  final Hub parent;
  final List<Integer> order = new ArrayList<>(StripLayout.clean(Pages.BAR_TOOLS.get()));
  int size = Pages.BAR_SIZE.get(), x, y;

  ToolbarEditor(Hub parent) {
    super(Client.text("自定义快捷栏"));
    this.parent = parent;
  }

  Button add(int dx, int dy, int w, String title, Runnable click) {
    return m_142416_(
        Button.m_253074_(Client.text(title), b -> click.run())
            .m_252987_(x + dx, y + dy, w, 16)
            .m_253136_());
  }

  void shift(int id, int step) {
    int from = order.indexOf(id);
    if (from >= 0 && from + step >= 0 && from + step < order.size())
      Collections.swap(order, from, from + step);
    m_232761_();
  }

  protected void m_7856_() {
    x = (f_96543_ - 310) / 2;
    y = (f_96544_ - 232) / 2;
    add(
        188,
        6,
        114,
        size == 0 ? "按钮大小 · 自动" : "按钮大小 · " + size,
        () -> {
          int i = 0;
          while (i < StripLayout.SIZES.length && size != StripLayout.SIZES[i]) i++;
          size = StripLayout.SIZES[(i + 1) % StripLayout.SIZES.length];
          m_232761_();
        });
    List<Integer> entries = new ArrayList<>(order);
    for (int id : StripLayout.AVAILABLE) if (!entries.contains(id)) entries.add(id);
    for (int i = 0; i < entries.size(); i++) {
      int id = entries.get(i),
          left = 8 + (i / 10) * 149,
          top = 38 + (i % 10) * 17,
          pos = order.indexOf(id);
      add(
          left,
          top,
          109,
          (pos < 0 ? "+ " : "§a" + (pos + 1) + " §r") + StripLayout.NAMES[id],
          () -> {
            if (!order.remove(Integer.valueOf(id))) order.add(id);
            m_232761_();
          });
      add(left + 110, top, 17, "↑", () -> shift(id, -1)).f_93623_ = pos > 0;
      add(left + 128, top, 17, "↓", () -> shift(id, 1)).f_93623_ =
          pos >= 0 && pos + 1 < order.size();
    }
    add(
        8,
        209,
        75,
        "恢复默认",
        () -> {
          order.clear();
          order.addAll(StripLayout.DEFAULT);
          size = 0;
          m_232761_();
        });
    add(169, 209, 63, "取消", this::m_7379_);
    add(
        235,
        209,
        67,
        "保存",
        () -> {
          Pages.BAR_TOOLS.set(new ArrayList<>(order));
          Pages.BAR_SIZE.set(size);
          Pages.CLIENT_CONFIG.save();
          parent.back();
        });
  }

  public void m_88315_(GuiGraphics g, int mx, int my, float tick) {
    m_280273_(g);
    Ui.panel(g, x, y, 310, 232);
    g.m_280056_(f_96547_, "快捷栏 · 已选 " + order.size() + " 项", x + 10, y + 10, 0x303030, false);
    g.m_280056_(f_96547_, "点击增减，箭头排序。容器操作仅在打开容器时显示。", x + 9, y + 25, 0x404040, false);
    super.m_88315_(g, mx, my, tick);
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    parent.back();
  }
}
