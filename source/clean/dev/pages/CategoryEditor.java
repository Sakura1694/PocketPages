package dev.pages;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.world.item.ItemStack;

final class CategoryEditor extends Screen {
  private record Entry(String key, String label, ItemStack icon, int base) {}

  private final PageSettings parent;
  private final List<Entry> registry = new ArrayList<>();
  private List<Entry> items = List.of();
  private List<Integer> ids;
  private CategoryRules rules;
  private int x, y, selected, deleted, groupTop, itemTop;
  private String status = "", query = "", name = "";
  private boolean members, byMod;
  private Button switcher;
  private final List<Entry> namespaces = new ArrayList<>();
  private final List<RegistryItems.Icon> icons;
  private Button filter;
  private EditBox search, edit;

  CategoryEditor(PageSettings parent, CategoryRules rules) {
    super(Client.text("分类管理"));
    this.parent = parent;
    this.rules = rules;
    ids = List.copyOf(rules.names().keySet());
    selected = ids.isEmpty() ? 0 : ids.get(0);
    icons = RegistryItems.entries();
    index();
  }

  private void index() {
    registry.clear();
    namespaces.clear();
    Map<String, Integer> counts = new TreeMap<>();
    for (var icon : icons) {
      var stack = icon.stack();
      int base =
          stack.m_41619_()
              ? Categories.MISC
              : Classifier.match(stack, icon.id(), rules.legacy()).type();
      registry.add(new Entry(icon.id(), icon.label(), stack, base));
      counts.merge(CategoryRules.namespace(icon.id()), 1, Integer::sum);
    }
    for (String ns : rules.mods().keySet()) counts.putIfAbsent(ns, 0);
    counts.forEach(
        (ns, n) -> namespaces.add(new Entry(ns, RegistryItems.modName(ns), ItemStack.f_41583_, n)));
  }

  private void switchMode(boolean mods, String input) {
    byMod = mods;
    members = false;
    itemTop = 0;
    status = "";
    query = input;
    search.m_94144_(query);
    refresh();
  }

  private void change(Entry item, int button) {
    CategoryRules updated;
    if (byMod) {
      if (button == 0 && Screen.m_96637_()) {
        switchMode(false, "@" + item.key + " ");
        return;
      }
      if (button == 0 && Screen.m_96638_()) {
        int id = rules.free();
        if (id < 1) {
          status = "没有可用的自定义分类";
          return;
        }
        String label = item.label.strip();
        if (label.isBlank() || label.length() > 16 || label.contains("§")) label = item.key;
        if (label.length() > 16) label = label.substring(0, 16);
        if (rules.names().containsValue(label)) {
          status = "同名分类已存在，选中它后左键归类";
          return;
        }
        updated = rules.rename(id, label).assignMod(item.key, id);
        status = updated.error();
        if (status.isEmpty()) {
          rules = updated;
          select(id);
        }
        return;
      }
      if (button == 0 && selected == 0) {
        status = "请先选分类，或 Shift 左键新建";
        return;
      }
      updated = rules.assignMod(item.key, button == 1 || type(item) == selected ? -1 : selected);
    } else {
      if (button == 0 && selected == 0) {
        status = "请先新建或选择一个分类";
        return;
      }
      int inherited = rules.inherited(item.key, item.base);
      int next =
          button == 1 ? -1 : type(item) != selected ? selected : inherited == selected ? 0 : -1;
      updated = rules.assign(item.key, next);
    }
    status = updated.error();
    if (status.isEmpty()) {
      rules = updated;
      refresh();
    }
  }

  private Button add(int dx, int dy, int w, String label, Runnable task) {
    return m_142416_(
        Button.m_253074_(Client.text(label), b -> task.run())
            .m_252987_(x + dx, y + dy, w, 16)
            .m_253136_());
  }

  private EditBox field(int dx, int dy, int w, String hint, int limit, String initial) {
    EditBox box = m_142416_(new EditBox(f_96547_, x + dx, y + dy, w, 14, Client.text(hint)));
    box.m_94199_(limit);
    box.m_257771_(Client.text(hint));
    box.m_94144_(initial);
    return box;
  }

  protected void m_7856_() {
    x = (f_96543_ - 318) / 2;
    y = (f_96544_ - 232) / 2;
    edit = field(9, 23, 99, "输入分类名", 16, name);
    edit.m_94151_(s -> name = s);
    add(8, 41, 33, "新建", () -> rename(true));
    add(43, 41, 33, "改名", () -> rename(false));
    add(
        78,
        41,
        32,
        "删除",
        () -> {
          if (selected > 0)
            confirm(
                "删除“" + rules.name(selected) + "”并取消各页对它的选择？",
                () -> {
                  deleted |= PageDraft.bit(selected);
                  rules = rules.delete(selected);
                  select(rules.names().keySet().stream().findFirst().orElse(0));
                });
        });
    search = field(119, 23, 126, "名称、拼音或 @模组ID", 320, query);
    search.m_94151_(
        s -> {
          query = s;
          itemTop = 0;
          refresh();
        });
    switcher = add(95, 208, 63, "", () -> switchMode(!byMod, ""));
    filter =
        add(
            249,
            22,
            61,
            "",
            () -> {
              members = !members;
              itemTop = 0;
              refresh();
            });
    add(
        8,
        208,
        84,
        "恢复默认",
        () ->
            confirm(
                "恢复默认 12 类并清空单件及模组规则？",
                () -> {
                  deleted |=
                      rules.legacy() ? rules.mask() : rules.mask() & ~CategoryRules.DEFAULT.mask();
                  rules = CategoryRules.DEFAULT;
                  index();
                  select(1);
                }));
    add(
        161,
        208,
        87,
        "应用到草稿",
        () -> {
          String error = rules.error();
          if (!error.isEmpty()) {
            status = error;
            return;
          }
          parent.applyCategories(rules, deleted, selected);
          m_7379_();
        });
    add(251, 208, 59, "取消", this::m_7379_);
    refresh();
  }

  private void confirm(String title, Runnable action) {
    parent.open(
        new ConfirmScreen(
            ok -> {
              parent.back();
              if (ok) action.run();
            },
            Client.text(title),
            Client.text("只修改分类草稿，物品不会被删除。")));
  }

  private void rename(boolean create) {
    int id = create ? rules.free() : selected;
    if (id < 1) {
      status = create ? "没有可用的自定义分类" : "请先选择分类";
      return;
    }
    CategoryRules next = rules.rename(id, name);
    status = next.error();
    if (status.isEmpty()) {
      rules = next;
      select(id);
    }
  }

  private void select(int id) {
    selected = id;
    ids = List.copyOf(rules.names().keySet());
    int line = ids.indexOf(id);
    groupTop = Math.max(0, Math.min(Math.max(groupTop, line - 7), line));
    itemTop = 0;
    edit.m_94144_("");
    status = "";
    refresh();
  }

  private int type(Entry entry) {
    return byMod ? rules.mods().getOrDefault(entry.key, 0) : rules.resolve(entry.key, entry.base);
  }

  private java.util.function.Predicate<Entry> searchFilter() {
    String q = query.stripLeading().toLowerCase(Locale.ROOT);
    if (!q.startsWith("@"))
      return entry -> Pinyin.matches(entry.label, entry.key, q.stripTrailing());
    String key = q.substring(1);
    if (byMod) return entry -> Pinyin.matches(entry.label, entry.key, key.strip());
    int space = key.indexOf(' ');
    if (space < 0) return entry -> CategoryRules.namespace(entry.key).contains(key);
    String prefix = key.substring(0, space) + ":", term = key.substring(space).strip();
    return entry -> entry.key.startsWith(prefix) && Pinyin.matches(entry.label, entry.key, term);
  }

  private void refresh() {
    ids = List.copyOf(rules.names().keySet());
    switcher.m_93666_(Client.text(byMod ? "按物品" : "按模组"));
    search.m_257771_(Client.text(byMod ? "模组名称或 ID" : "名称、拼音或 @模组ID"));
    items =
        (byMod ? namespaces : registry)
            .stream().filter(e -> !members || type(e) == selected).filter(searchFilter()).toList();
    filter.m_93666_(Client.text(members ? "显示全部" : "仅看本类"));
    scroll(0, true);
    scroll(0, false);
  }

  private void scroll(int delta, boolean groups) {
    if (groups) groupTop = Math.max(0, Math.min(groupTop + delta, ids.size() - 8));
    else itemTop = Math.max(0, Math.min(itemTop + delta, items.size() - 8));
  }

  public boolean m_6050_(double mx, double my, double delta) {
    if (mx >= x + 7 && mx < x + 311 && my >= y + 40 && my < y + 197) {
      scroll(-(int) Math.signum(delta), mx < x + 115);
      return true;
    }
    return super.m_6050_(mx, my, delta);
  }

  public boolean m_6375_(double mx, double my, int button) {
    if (mx >= x + 8 && mx < x + 110 && my >= y + 60 && my < y + 196) {
      int i = groupTop + (int) (my - y - 60) / 17;
      if (i < ids.size()) {
        select(ids.get(i));
        if (button == 1) edit.m_94144_(rules.name(selected));
      }
      return true;
    }
    if (mx >= x + 118
        && mx < x + 310
        && my >= y + 42
        && my < y + 186
        && (button == 0 || button == 1)) {
      int i = itemTop + (int) (my - y - 42) / 18;
      if (i >= items.size()) return true;
      change(items.get(i), button);
      return true;
    }
    return super.m_6375_(mx, my, button);
  }

  private void label(GuiGraphics g, String text, int dx, int dy, int w, int color) {
    g.m_280056_(f_96547_, f_96547_.m_92834_(text, w), x + dx, y + dy, color, false);
  }

  public void m_88315_(GuiGraphics g, int mx, int my, float tick) {
    m_280273_(g);
    Ui.panel(g, x, y, 318, 232);
    label(g, (byMod ? "模组归类 · " : "分类管理 · ") + ids.size(), 8, 9, 101, 0x404040);
    label(g, selected == 0 ? "未选择" : rules.name(selected), 118, 9, 103, 0x404040);
    String range =
        items.isEmpty()
            ? "0 项"
            : (itemTop + 1) + "–" + Math.min(items.size(), itemTop + 8) + "/" + items.size();
    label(g, range, 223, 9, 87, 0x404040);
    g.m_280509_(x + 7, y + 59, x + 111, y + 197, 0xff555555);
    g.m_280509_(x + 117, y + 41, x + 311, y + 187, 0xff555555);
    String tip = "";
    for (int i = 0; i < 8; i++) {
      if (groupTop + i < ids.size()) {
        int id = ids.get(groupTop + i), top = y + 60 + i * 17;
        boolean over = mx >= x + 8 && mx < x + 110 && my >= top && my < top + 17;
        g.m_280509_(
            x + 8,
            top,
            x + 110,
            top + 16,
            id == selected ? 0xff376847 : over ? 0xff858585 : 0xff686868);
        label(g, rules.name(id), 11, 64 + i * 17, 95, id == selected ? 0xffffdd55 : -1);
        if (over) tip = rules.name(id) + " · 右键填入名称";
      }
      if (itemTop + i < items.size()) {
        Entry item = items.get(itemTop + i);
        int top = y + 42 + i * 18;
        boolean over = mx >= x + 118 && mx < x + 310 && my >= top && my < top + 18;
        int group = type(item);
        boolean picked = group > 0 && group == selected;
        g.m_280509_(
            x + 118, top, x + 310, top + 17, picked ? 0xff376847 : over ? 0xff858585 : 0xff686868);
        if (byMod) {
          label(g, item.label, 121, 47 + i * 18, 92, -1);
          label(g, "" + item.base, 215, 47 + i * 18, 28, 0xffbbddff);
        } else {
          g.m_280480_(item.icon, x + 119, top);
          label(g, item.label, 138, 47 + i * 18, 106, -1);
        }
        String label = group == 0 ? (byMod ? "自动" : "未分类") : rules.name(group);
        label(g, label, 246, 47 + i * 18, 62, picked ? 0xffffdd55 : 0xffdddddd);
        if (over)
          tip =
              byMod
                  ? item.label + " · " + item.key + " · " + item.base + " 种物品"
                  : item.key
                      + " · "
                      + (rules.items().containsKey(item.key)
                          ? "单件指定"
                          : rules.mods().containsKey(CategoryRules.namespace(item.key))
                              ? "模组规则"
                              : "自动识别")
                      + " · "
                      + label;
      }
    }
    if (items.isEmpty())
      label(g, members ? "本类无匹配，点“显示全部”添加" : (byMod ? "无匹配模组" : "无匹配物品"), 126, 103, 177, 0xdddddd);
    if (ids.size() > 8) {
      int top = y + 60 + groupTop * 136 / ids.size();
      g.m_280509_(x + 107, top, x + 110, top + 1088 / ids.size(), 0xffdddddd);
    }
    if (items.size() > 8) {
      int size = Math.max(6, 1152 / items.size());
      int top = y + 42 + (144 - size) * itemTop / (items.size() - 8);
      g.m_280509_(x + 307, top, x + 310, top + size, 0xffdddddd);
    }
    label(g, byMod ? "左键归类，右键取消，Ctrl 左键查看" : "左键加入或移出，右键恢复上级规则", 118, 190, 192, 0x404040);
    label(
        g,
        status.isEmpty()
            ? (byMod ? "Shift 左键以模组名新建分类并归入" : rules.legacy() ? "沿用旧分类，恢复默认可切换至新版" : "滚轮翻阅")
            : status,
        8,
        199,
        302,
        status.isEmpty() ? 0x404040 : 0x990000);
    super.m_88315_(g, mx, my, tick);
    if (!tip.isEmpty()) g.m_280557_(f_96547_, Client.text(tip), mx, my);
  }

  public void m_86600_() {
    edit.m_94120_();
    search.m_94120_();
  }

  public void m_7379_() {
    parent.back();
  }

  public boolean m_7043_() {
    return false;
  }
}
