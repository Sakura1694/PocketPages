package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;

final class Hub extends PanelHost {
  private static final String[] TABS = {
    "常用操作", "页面管理", "物品分类", "拾取规则", "界面布局", "操作按键", "编辑设置", "整理方式"
  };
  final AbstractContainerScreen<?> parent;
  private int x, y, tab, start, pending = SortOrder.normalize(Pages.mode), seen = Pages.revision;
  private String confirm = "";
  private long expires;
  private boolean box;

  Hub(AbstractContainerScreen<?> parent, int tab) {
    super(Client.text("分页背包"));
    this.parent = parent;
    this.tab = tab;
    start = Math.max(0, Math.min(Pages.SIZE - 5, Pages.shown - 2));
    box = Tools.chest(parent);
    if (box) pending = Pages.boxMode;
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    Client.dismiss(this);
  }

  void tickMain() {
    if (seen != Pages.revision || !confirm.isEmpty() && Util.m_137550_() > expires) {
      seen = Pages.revision;
      confirm = "";
      m_232761_();
    }
  }

  private void exit(Runnable task) {
    m_7379_();
    task.run();
  }

  private void setTab(int next) {
    tab = next;
    confirm = "";
    m_232761_();
  }

  private void configure(boolean groups) {
    PageSettings cfg = new PageSettings(parent);
    cfg.home = this;
    cfg.goCategories = groups;
    open(cfg);
  }

  private Button add(int dx, int dy, int w, String label, Runnable run) {
    return m_142416_(
        Button.m_253074_(Client.text(label), btn -> run.run())
            .m_252987_(x + dx, y + dy, w, 18)
            .m_253136_());
  }

  private Button full(int r, String name, Runnable run) {
    return add(93, 29 + 22 * r, 199, name, run);
  }

  private Button half(int r, int c, String name, Runnable run) {
    return add(93 + 101 * c, 29 + 22 * r, 98, name, run);
  }

  private void toggle(int r, String name, BooleanValue key) {
    full(
        r,
        name + flag(key.get()),
        () -> {
          key.set(!key.get());
          Pages.CLIENT_CONFIG.save();
          m_232761_();
        });
  }

  private static String flag(boolean on) {
    return on ? "  §a开" : "  关";
  }

  private void action(int row, int col, String op, String name) {
    boolean ask = op.equals("dump") || op.equals("take");
    half(
        row,
        col,
        op.equals(confirm) ? "§e确认" + name : name,
        () -> {
          if (ask && (!op.equals(confirm) || Util.m_137550_() > expires)) {
            expires = Util.m_137550_() + 2800;
            confirm = op;
            m_232761_();
            return;
          }
          exit(() -> Tools.send(parent, op, 0));
        });
  }

  private void server(String key, boolean value) {
    Pages.NET.sendToServer(
        new Pages.Action(key, value ? 1 : 0, 0, "", 0, 0, 0, Client.menuId(parent), Pages.shown));
  }

  private void turn(int by) {
    start = (int) Math.max(0L, Math.min((long) Pages.SIZE - 5, (long) start + by));
    m_232761_();
  }

  boolean scrollMain(double mx, double my, double delta) {
    if (tab != 1 || delta == 0 || mx < x + 90) return false;
    turn(delta > 0 ? -1 : 1);
    return true;
  }

  void initMain() {
    x = (f_96543_ - 302) / 2;
    y = (f_96544_ - 222) / 2;
    for (int i = 0; i < TABS.length; i++) {
      int index = i;
      add(9, 29 + 22 * i, 73, (tab == i ? "§e› " : "") + TABS[i], () -> setTab(index));
    }
    add(9, 199, 73, "返回", this::m_7379_);
    switch (tab) {
      case 0 -> {
        half(0, 0, "选择页面", () -> setTab(1));
        half(0, 1, "搜索物品", () -> exit(() -> Tools.search(parent)));
        half(1, 0, Rails.open(parent) ? "收起侧栏" : "展开侧栏", () -> exit(() -> Rails.toggle(parent)));
        half(1, 1, "多选物品", () -> exit(() -> Selection.begin(parent, -1)));
        action(2, 0, "sort", "整理本页");
        action(2, 1, "all", "整理全部页");
        action(3, 0, "freeze", Pages.locks == -1 ? "解锁本页" : "锁定本页");
        half(
            3,
            1,
            "锁定格子",
            () ->
                exit(
                    () -> {
                      QuickBar.reset();
                      Tools.lockMode = true;
                    }));
        action(4, 0, "undo", "撤回操作");
        half(
            4,
            1,
            "编辑模式" + flag(QuickBar.editing(parent)),
            () -> exit(() -> QuickBar.toggle(parent)));
        if (Tools.chest(parent)) {
          action(5, 0, "put", "存入同类");
          action(5, 1, "refill", "补满已有");
          action(6, 0, "dump", "存入本页");
          action(6, 1, "take", "全部取出");
          action(7, 0, "box", "整理容器");
          half(7, 1, "整理方式", () -> setTab(7));
        } else full(5, "整理方式", () -> setTab(7));
      }
      case 1 -> {
        start = Math.max(0, Math.min(Pages.SIZE - 5, start));
        for (int i = 0; i < 5 && start + i < Pages.SIZE; i++) {
          int page = start + i;
          String name = Pages.pageName(page);
          if (!name.equals("第" + (page + 1) + "页")) name = (page + 1) + "  " + name;
          full(
              i,
              (page == Pages.shown ? "§e› " : "") + f_96547_.m_92834_(name, 176),
              () -> exit(() -> Client.turns.choose(page, Util.m_137550_())));
        }
        half(5, 0, "上五页", () -> turn(-5)).f_93623_ = start > 0;
        half(5, 1, "下五页", () -> turn(5)).f_93623_ = start < Pages.SIZE - 5;
        full(6, "名称、页数、行数和分类", () -> configure(false));
        half(7, 0, "上一页", () -> exit(() -> QuickBar.press(parent, 0, 0)));
        half(7, 1, "下一页", () -> exit(() -> QuickBar.press(parent, 2, 0)));
      }
      case 2 -> {
        full(0, "管理分类与模组物品", () -> configure(true));
        full(1, "设置各页接收的分类", () -> configure(false));
        full(5, "拾取时如何分配", () -> setTab(3));
      }
      case 3 -> {
        full(0, (Pages.autoPickup ? "" : "§a✔ ") + "先放当前页，手动整理", () -> server("pickupMode", false));
        full(1, (Pages.autoPickup ? "§a✔ " : "") + "按页面分类自动分配", () -> server("pickupMode", true));
        full(6, "设置页面分类", () -> configure(false));
      }
      case 4 -> {
        full(6, "自定义快捷栏", () -> open(new ToolbarEditor(this)));
        toggle(0, "经典工具栏", Pages.CLASSIC);
        toggle(1, "精简栏折叠为单个按钮", Pages.MINI);
        toggle(2, "精简栏优先放在上方", Pages.ABOVE);
        toggle(3, "锁定界面位置", Pages.LOCK_UI);
        full(
            4,
            "重置面板位置",
            () -> {
              Panels.resetPositions();
              m_232761_();
            });
        if (Client.inventory(parent)) {
          full(
                      5,
                      "恢复已隐藏的容器  (" + Pages.QUIET.get().size() + ")",
                      () -> {
                        ScreenRules.clear();
                        m_232761_();
                      })
                  .f_93623_ =
              !Pages.QUIET.get().isEmpty();
        } else full(5, "对此类容器隐藏分页和手势", () -> exit(() -> ScreenRules.toggle(parent)));
      }
      case 5 -> {
        toggle(0, "物品格上滚轮换行", Pages.BAG_WHEEL);
        toggle(1, "容器中接管 Shift 连续转移", Pages.SWIPES);
      }
      case 6 -> {
        full(
            0,
            "本次编辑模式" + flag(QuickBar.editing(parent)),
            () -> exit(() -> QuickBar.toggle(parent)));
        full(1, "个人作弊" + flag(Pages.cheats), () -> server("editing", !Pages.cheats));
        half(2, 0, "人物属性", () -> exit(() -> Client.overlay(new PlayerScreen(parent, false))))
                .f_93623_ =
            Pages.cheats;
        half(2, 1, "人物效果", () -> exit(() -> Client.overlay(new PlayerScreen(parent, true))))
                .f_93623_ =
            Pages.cheats;
        toggle(3, "跳过销毁确认", Pages.SKIP_DELETE);
      }
      case 7 -> {
        if (Tools.chest(parent)) {
          half(
              0,
              0,
              (box ? "§e› " : "") + "容器",
              () -> {
                if (!box) pending = Pages.boxMode;
                box = true;
                m_232761_();
              });
          half(
              0,
              1,
              (!box ? "§e› " : "") + "本页",
              () -> {
                if (box) pending = Pages.mode;
                box = false;
                m_232761_();
              });
        }
        for (int i = 0; i < 5; i++) {
          int id = i;
          half(
              1 + i / 2,
              i % 2,
              (SortOrder.key(pending) == i ? "§a✔ " : "") + SortOrder.KEYS[i],
              () -> {
                pending = SortOrder.withKey(pending, id);
                m_232761_();
              });
        }
        for (int i = 0; i < 3; i++) {
          int layout = i * 5;
          add(
              93 + i * 67,
              125,
              65,
              (SortOrder.layout(pending) == layout ? "§a✔ " : "")
                  + new String[] {"普通", "按列", "按行"}[i],
              () -> {
                pending = SortOrder.withLayout(pending, layout);
                m_232761_();
              });
        }
        full(
            7,
            box ? "应用并整理容器" : "应用并整理本页",
            () -> exit(() -> Tools.send(parent, box ? "boxMode" : "mode", pending)));
      }
    }
  }

  private void hint(GuiGraphics g, int top, String... lines) {
    for (String line : lines) {
      g.m_280056_(f_96547_, f_96547_.m_92834_(line, 199), x + 94, y + top, 0x353535, false);
      top += 15;
    }
  }

  void drawMain(GuiGraphics g, int mx, int my, float partial) {
    m_280273_(g);
    Ui.panel(g, x, y, 302, 222);
    g.m_280509_(x + 86, y + 8, x + 87, y + 214, 0xff858585);
    g.m_280509_(x + 87, y + 8, x + 88, y + 214, 0xffeeeeee);
    g.m_280056_(f_96547_, "分页背包", x + 13, y + 11, 0x343434, false);
    hint(g, 11, TABS[tab] + "    " + (Pages.shown + 1) + " / " + Pages.SIZE);
    switch (tab) {
      case 0 -> {
        if (!Tools.chest(parent)) hint(g, 171, "按住 Alt 再右键，可临时编辑。", "编辑或锁格时按 Esc 结束。");
      }
      case 2 -> hint(g, 86, "修改分类后，先应用分类草稿，", "再在页面管理中点“保存全部”。");
      case 3 -> hint(g, 86, "地面拾取优先使用快捷栏。", "当前页放不下时会继续找可用页。", "切换规则不会搬动已有物品。");
      case 4 -> hint(g, 188, "Alt + 拖动快捷栏，Alt + P 打开设置。");
      case 5 ->
          hint(
              g,
              82,
              "默认按键 · 在按键绑定中可改",
              "Alt + P    工具与设置",
              "Alt + X    展开背包",
              "Alt + M   编辑模式",
              "Ctrl + F   搜索",
              "中键整理，Shift + 中键整理全部",
              "工具栏上滚轮翻页");
      case 6 -> hint(g, 132, "普通右键拆分，Alt + 右键编辑。", "编辑模式仅对当前界面有效。", "关闭个人作弊会清空撤回记录。");
      case 7 -> hint(g, 156, "当前选择    " + SortOrder.label(pending));
    }
    widgets(g, mx, my, partial);
  }
}
