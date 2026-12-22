package dev.pages;

import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

final class PageSettings extends PanelHost {
  static final int TRACK = 152;
  static int sequence;
  final Screen parent;
  PageDraft draft;
  int x;
  int y;
  int request;
  int grab = -1;
  int drag = -1;
  boolean marking;
  boolean loading;
  long deadline;
  String msg = "";
  EditBox name;
  EditBox count;
  EditBox heightBox;
  EditBox jump;
  Button save;
  CategoryRules categories = CategoryRules.DEFAULT;
  int groupPage;
  static final int PER_PAGE = 12;
  final Button[] types = new Button[PER_PAGE];
  final int[] keys = new int[PER_PAGE];
  Button prevGroup, nextGroup;

  @Override
  void open(Screen panel) {
    drag = grab = -1;
    super.open(panel);
  }

  void applyCategories(CategoryRules rules, int deleted, int current) {
    categories = rules;
    draft.retainGroups(rules.mask() & ~deleted);
    groupPage =
        Math.max(0, new java.util.ArrayList<>(rules.names().keySet()).indexOf(current)) / PER_PAGE;
    refresh();
    msg = "已更新分类草稿，保存全部后生效";
  }

  Hub home;
  boolean goCategories;

  PageSettings(Screen parent) {
    super(Client.text("页面设置"));
    this.parent = parent;
  }

  Button add(int dx, int dy, int w, String title, Runnable run) {
    return (Button)
        this.m_142416_(
            Button.m_253074_(Client.text(title), b -> run.run())
                .m_252987_(this.x + dx, this.y + dy, w, 16)
                .m_253136_());
  }

  EditBox number(int dx, int w, int len, String title) {
    EditBox box =
        (EditBox)
            this.m_142416_(
                new EditBox(this.f_96547_, this.x + dx, this.y + 136, w, 14, Client.text(title)));
    box.m_94199_(len);
    box.m_94153_(s -> s.matches("[0-9]*"));
    return box;
  }

  int parse(EditBox b) {
    try {
      return Integer.parseInt(b.m_94155_());
    } catch (NumberFormatException var3) {
      return 0;
    }
  }

  boolean valid() {
    return this.parse(this.count) > 0
        && this.parse(this.heightBox) >= 3
        && this.parse(this.heightBox) <= 20;
  }

  private void editRules(boolean bindings) {
    if (draft.current >= Pages.SIZE) {
      msg = "请先保存新增的页面";
      return;
    }
    if (bindings)
      Pages.NET.sendToServer(new PageFilter.Query(0, draft.current, "bindings", List.of()));
    else open(new FilterScreens.Editor(this, draft.current));
  }

  void initMain() {

    this.x = (this.f_96543_ - 318) / 2;
    this.y = (this.f_96544_ - 236) / 2;
    this.add(238, 213, 73, "取消", this::m_7379_);
    this.add(
        109,
        213,
        47,
        "配置",
        () -> {
          open(new Panels.Config((AbstractContainerScreen<?>) this.parent, this));
        });
    if (this.draft == null) {
      if (this.deadline == 0L && this.msg.isEmpty()) {
        this.send(-1, List.of());
      }
    } else {
      this.name =
          (EditBox)
              this.m_142416_(
                  new EditBox(
                      this.f_96547_, this.x + 110, this.y + 20, 199, 15, Client.text("页面名称")));
      this.name.m_94199_(24);
      this.name.m_94151_(
          s -> {
            if (!this.loading) {
              this.draft.rename(s);
            }
          });

      for (int i = 0; i < PER_PAGE; i++) {
        int at = i;
        types[i] =
            add(
                109 + i % 4 * 51,
                51 + i / 4 * 18,
                49,
                "",
                () -> {
                  if (keys[at] != 0) draft.toggle(keys[at]);
                  refresh();
                });
      }
      prevGroup =
          add(
              109,
              111,
              16,
              "<",
              () -> {
                groupPage--;
                refresh();
              });
      nextGroup =
          add(
              127,
              111,
              16,
              ">",
              () -> {
                groupPage++;
                refresh();
              });
      add(145, 111, 54, "分类管理", () -> open(new CategoryEditor(this, categories)));
      add(201, 111, 54, "限定物品", () -> editRules(false));
      add(257, 111, 54, "物品绑定", () -> editRules(true));
      this.heightBox = this.number(158, 25, 2, "行数");
      this.count = this.number(254, 38, 10, "总页数");
      this.count.m_94144_(this.draft.size + "");
      this.add(139, 135, 16, "-", () -> this.adjust(this.heightBox, -1));
      this.add(186, 135, 16, "+", () -> this.adjust(this.heightBox, 1));
      this.add(235, 135, 16, "-", () -> this.adjust(this.count, -1));
      this.add(295, 135, 16, "+", () -> this.adjust(this.count, 1));
      this.add(
          7,
          178,
          43,
          "全选",
          () -> {
            this.draft.all = true;
            this.draft.exceptions.clear();
          });
      this.add(52, 178, 44, "反选", () -> this.draft.all = !this.draft.all);
      this.jump = this.number(8, 56, 10, "目标页");
      this.jump.m_253211_(this.y + 214);
      this.jump.m_257771_(Client.text("输入页码"));
      this.add(
          68,
          213,
          28,
          "跳页",
          () -> {
            int n = this.parse(this.jump);
            if (n >= 1 && n <= this.draft.size && this.valid()) {
              this.draft.select(n - 1);
              this.showCurrent();
            } else {
              this.msg = "请检查输入的页码";
            }
          });
      String[] actions = new String[] {"同步分类", "同步行数", "同步全部"};

      for (int i = 0; i < 3; i++) {
        int j = i;
        this.add(109 + i * 68, 171, 66, actions[i], () -> this.sync(j));
      }

      this.save =
          this.add(
              160,
              213,
              74,
              "保存全部",
              () -> {
                if (this.valid()) {
                  this.send(this.draft.current, this.draft.snapshot());
                }
              });
      this.count.m_94151_(
          s -> {
            int n = this.parse(this.count);
            if (n > 0) {
              int prev = this.draft.current;
              this.draft.resize(n);
              if (prev != this.draft.current) {
                this.showCurrent();
              }
            }

            this.refresh();
          });
      this.heightBox.m_94151_(
          s -> {
            if (!this.loading) {
              int r = this.parse(this.heightBox);
              if (r >= 3 && r <= 20) {
                this.draft.rows(r);
              }

              this.refresh();
            }
          });
      this.showCurrent();
    }
  }

  void adjust(EditBox b, int step) {
    long n = (long) this.parse(b) + step;
    b.m_94144_(
        (b == this.count ? Math.max(1L, Math.min(2147483647L, n)) : Math.max(3L, Math.min(20L, n)))
            + "");
  }

  void sync(int n) {
    if (this.valid()) {
      int total = this.draft.selected() - (this.draft.checked(this.draft.current) ? 1 : 0);
      if (total <= 0) {
        this.msg = "请勾选其他页面";
      } else {
        this.draft.sync(n == 0 || n == 2, n == 1 || n == 2);
        this.msg = "已同步 " + total + " 页，保存后生效";
      }
    }
  }

  void showCurrent() {
    this.loading = true;
    this.name.m_94144_(this.draft.entry().name());
    this.name.m_257771_(Client.text("第" + (this.draft.current + 1) + "页"));
    this.heightBox.m_94144_(this.draft.entry().rows() + "");
    this.loading = false;
    this.refresh();
  }

  void refresh() {
    this.save.f_93623_ = this.valid();
    this.msg = "";

    List<Integer> ids = List.copyOf(categories.names().keySet());
    groupPage = Math.max(0, Math.min(groupPage, Math.max(0, ids.size() - 1) / PER_PAGE));
    prevGroup.f_93623_ = groupPage > 0;
    nextGroup.f_93623_ = (groupPage + 1) * PER_PAGE < ids.size();
    for (int i = 0; i < PER_PAGE; i++) {
      int j = groupPage * PER_PAGE + i;
      int key = keys[i] = j < ids.size() ? ids.get(j) : 0;
      types[i].f_93624_ = key != 0;
      types[i].f_93623_ = key != 0;
      if (key == 0) continue;
      String full = categories.name(key);
      String shortName =
          this.f_96547_.m_92895_(full) <= 45 ? full : this.f_96547_.m_92834_(full, 35) + "…";
      types[i].m_93666_(
          Client.text((PageDraft.matches(draft.entry().groups(), key) ? "§e" : "") + shortName));
      types[i].m_257544_(Tooltip.m_257550_(Client.text(full + " · 点击切换优先存入")));
    }
  }

  void send(int page, List<PageDraft.Entry> entries) {
    if (this.deadline == 0L) {
      if (!PageNetwork.fitsSettings(entries, categories)) {
        msg = "设置数据过大，请减少自定义条目或页面差异";
        return;
      }
      this.request = ++sequence;
      this.deadline = Util.m_137550_() + 10000L;
      Pages.NET.sendToServer(new Pages.Configure(this.request, page, entries, categories));
    }
  }

  void tickMain() {
    if (this.draft != null) {
      this.name.m_94120_();
      this.heightBox.m_94120_();
      this.count.m_94120_();
      this.jump.m_94120_();
    }

    if (this.deadline != 0L) {
      if (Pages.configReply != null && Pages.configReply.request() == this.request) {
        this.deadline = 0L;
        if (!Pages.configReply.error().isEmpty()) {
          this.msg = Pages.configReply.error();
          return;
        }

        if (this.draft == null) {
          categories = Pages.categories;
          this.draft = new PageDraft(Pages.configReply.entries(), Pages.configReply.selected());
          this.m_232761_();
          if (goCategories) {
            goCategories = false;
            open(new CategoryEditor(this, categories));
          }
        } else {
          this.m_7379_();
        }
      } else if (Util.m_137550_() > this.deadline) {
        this.deadline = 0L;
        this.msg = "请求超时，请重新打开";
      }
    }
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    if (home != null) home.back();
    else Client.dismiss(this);
  }

  boolean typeMain(char c, int mods) {
    return this.deadline != 0L || super.typeMain(c, mods);
  }

  boolean keyMain(int key, int scan, int mods) {
    return this.deadline == 0L || this.draft == null && key == 256
        ? super.keyMain(key, scan, mods)
        : true;
  }

  int max() {
    return Math.max(0, this.draft.size - 8);
  }

  int thumb() {
    return Math.max(8, 1216 / this.draft.size);
  }

  int offset() {
    return (int) ((long) (152 - this.thumb()) * this.draft.first / this.max());
  }

  void slide(double my) {
    this.draft.scrollTo(
        (int) Math.round((my - this.y - 21.0 - this.grab) * this.max() / (152 - this.thumb())));
  }

  int row(double my) {
    return this.draft.first + Math.max(0, Math.min(7, (int) (my - this.y - 21.0) / 19));
  }

  boolean scrollMain(double mx, double my, double delta) {
    if (this.draft != null && mx >= this.x + 6 && mx < this.x + 102) {
      this.draft.scrollTo(this.draft.first - (int) Math.signum(delta));
      return true;
    } else {
      return super.scrollMain(mx, my, delta);
    }
  }

  boolean clickMain(double mx, double my, int b) {
    if (this.deadline != 0L && this.draft != null) {
      return true;
    } else {
      if (this.draft != null && my >= this.y + 21 && my < this.y + 173) {
        if (b == 0 && this.max() > 0 && mx >= this.x + 96 && mx < this.x + 102) {
          int at = (int) (my - this.y - 21.0) - this.offset();
          this.grab = at >= 0 && at < this.thumb() ? at : this.thumb() / 2;
          this.slide(my);
          return true;
        }

        if (mx >= this.x + 6 && mx < this.x + 96) {
          int n = this.row(my);
          if (n >= this.draft.size) {
            return true;
          }

          this.m_7522_(null);
          if (mx < this.x + 23 || b == 1) {
            this.drag = b;
            this.marking = b == 0 && !this.draft.checked(n);
            this.draft.check(n, this.marking);
          } else if (this.valid()) {
            this.draft.select(n);
            this.showCurrent();
          }

          return true;
        }
      }

      return super.clickMain(mx, my, b);
    }
  }

  boolean dragMain(double mx, double my, int b, double dx, double dy) {
    if (this.grab >= 0) {
      this.slide(my);
      return true;
    } else if (this.drag != b) {
      return super.dragMain(mx, my, b, dx, dy);
    } else {
      int n = this.row(my);
      int prev = this.row(my - dy);

      for (int i = Math.min(n, prev); i <= Math.max(n, prev) && i < this.draft.size; i++) {
        this.draft.check(i, this.marking);
      }

      return true;
    }
  }

  boolean releaseMain(double mx, double my, int b) {
    this.drag = this.grab = -1;
    return super.releaseMain(mx, my, b);
  }

  void label(GuiGraphics g, String s, int dx, int dy, int w, int color) {
    g.m_280056_(
        this.f_96547_, this.f_96547_.m_92834_(s, w), this.x + dx, this.y + dy, color, false);
  }

  void drawMain(GuiGraphics g, int mx, int my, float t) {
    this.m_280273_(g);
    Ui.panel(g, this.x, this.y, 318, 236);
    int ink = 3355443;
    if (this.draft == null) {
      this.label(g, this.msg.isEmpty() ? "正在读取…" : this.msg, 16, 25, 267, ink);
      widgets(g, mx, my, t);
    } else {
      g.m_280509_(this.x + 103, this.y + 6, this.x + 104, this.y + 229, -7829368);
      this.label(g, "页面目录", 7, 8, 40, ink);
      String range =
          this.draft.first + 1 + "–" + Math.min((long) this.draft.size, this.draft.first + 8L);
      this.label(g, range, 49, 8, 51, ink);

      for (int i = 0; i < 8 && this.draft.first + i < this.draft.size; i++) {
        int n = this.draft.first + i;
        int top = 21 + i * 19;
        boolean active = n == this.draft.current;
        boolean over =
            mx >= this.x + 6 && mx < this.x + 96 && my >= this.y + top && my < this.y + top + 18;
        g.m_280509_(this.x + 6, this.y + top, this.x + 96, this.y + top + 18, -15132391);
        g.m_280509_(
            this.x + 7, this.y + top + 1, this.x + 95, this.y + top + 17, over ? -1 : -5592406);
        g.m_280509_(
            this.x + 8,
            this.y + top + 2,
            this.x + 94,
            this.y + top + 16,
            active ? -12361077 : -10066330);
        g.m_280509_(this.x + 10, this.y + top + 3, this.x + 22, this.y + top + 15, -14408668);
        g.m_280509_(this.x + 11, this.y + top + 4, this.x + 21, this.y + top + 14, -11839899);
        if (this.draft.checked(n)) {
          g.m_280488_(this.f_96547_, "x", this.x + 13, this.y + top + 5, -9629);
        }

        String name = this.draft.at(n).name();
        this.label(
            g, name.isBlank() ? "第" + (n + 1) + "页" : name, 24, top + 5, 68, active ? -8313 : -1);
      }

      if (this.max() > 0) {
        int bar = this.y + 21 + this.offset();
        g.m_280509_(this.x + 97, this.y + 21, this.x + 101, this.y + 173, -13421773);
        g.m_280509_(this.x + 98, bar, this.x + 101, bar + this.thumb(), -1118482);
      }

      this.label(g, "已选 " + this.draft.selected() + " 页", 7, 200, 92, ink);
      this.label(g, "第 " + (this.draft.current + 1) + " 页 · 页面名称", 109, 8, 130, ink);
      this.label(
          g,
          "优先存入（空选通用） "
              + (groupPage + 1)
              + "/"
              + Math.max(1, (categories.names().size() + PER_PAGE - 1) / PER_PAGE),
          109,
          39,
          145,
          ink);
      this.label(g, "已选 " + Integer.bitCount(this.draft.entry().groups()) + " 项", 260, 39, 52, ink);
      this.label(g, "容量 " + 9 * draft.entry().rows() + " 格", 242, 8, 70, ink);
      this.label(g, "行数", 109, 139, 28, ink);
      this.label(g, "页数", 208, 139, 26, ink);
      g.m_280509_(this.x + 109, this.y + 155, this.x + 311, this.y + 156, -7829368);
      this.label(g, "批量设置 · 将当前参数同步到勾选页", 109, 159, 202, 2443155);
      String info =
          this.deadline != 0L
              ? "保存中…"
              : (!this.valid()
                  ? "行数 3～20，页数为正整数"
                  : (this.msg.isEmpty() ? "切换页面保留草稿，保存全部后生效" : this.msg));
      this.label(
          g,
          info,
          109,
          194,
          202,
          this.valid() && (this.msg.isEmpty() || this.msg.startsWith("已同步")) ? ink : 10035746);
      widgets(g, mx, my, t);

      for (int i = 0; i < PER_PAGE; i++) {
        if (PageDraft.matches(this.draft.entry().groups(), keys[i])) {
          g.m_280637_(this.types[i].m_252754_(), this.types[i].m_252907_(), 49, 16, -9371);
        }
      }
    }
  }
}
