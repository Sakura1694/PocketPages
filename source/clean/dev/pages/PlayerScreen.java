package dev.pages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraftforge.registries.ForgeRegistries;

final class PlayerScreen extends Screen {
  static final List<String> FIRST =
      List.of(
          "pocketpages:current_health",
          "minecraft:generic.max_health",
          "minecraft:generic.attack_damage",
          "minecraft:generic.attack_speed",
          "minecraft:generic.movement_speed",
          "minecraft:generic.armor",
          "minecraft:generic.armor_toughness",
          "minecraft:generic.knockback_resistance",
          "minecraft:generic.luck");
  static int sequence;
  final Screen parent;
  final boolean effects;
  final Map<String, PlayerEdits.Stat> values = new HashMap<>();
  int x;
  int y;
  int token;
  long deadline;
  String message = "";
  boolean activeOnly;
  boolean infinite;
  boolean failed;
  boolean dirty;
  Runnable afterSave;
  final Map<String, String> instantInputs = new HashMap<>();

  void commitThen(Runnable navigate) {
    if (token != 0) return;
    if (!dirty || selected().isEmpty()) {
      navigate.run();
      return;
    }
    if (instant()) {
      // Switching rows must never activate an instant effect on the player.
      instantInputs.put(selected(), number.m_94155_());
      navigate.run();
      return;
    }
    apply();
    if (token != 0) afterSave = navigate;
  }

  void select(String id, boolean pinIt) {
    if (!selected().equals(id)) {
      var entry =
          picker.list.matches.stream().filter(e -> e.id().equals(id)).findFirst().orElse(null);
      if (entry == null) return;
      picker.list.selected = entry;
      load();
    }
    if (pinIt) togglePin();
    else {
      m_7522_(number);
      number.m_94201_();
      number.m_94208_(0);
    }
  }

  void choose(String id, boolean pinIt) {
    if (selected().equals(id)) select(id, pinIt);
    else commitThen(() -> select(id, pinIt));
  }

  Set<MobEffect> visibleEffects = Set.of();
  Picker picker;
  Button apply;
  Button other;
  Button limit;
  Button minus;
  Button plus;
  Button filter;
  Button pin;
  EffectPins pins;
  EditBox search;
  EditBox number;
  EditBox duration;

  PlayerScreen(Screen parent, boolean effects) {
    super(Client.text(effects ? "Buff · 状态效果" : "人物 · 基础属性"));
    this.parent = parent;
    this.effects = effects;
  }

  Button button(int dx, int dy, int w, String name, Runnable action) {
    return (Button)
        this.m_142416_(
            Button.m_253074_(Client.text(name), b -> action.run())
                .m_252987_(this.x + dx, this.y + dy, w, 17)
                .m_253136_());
  }

  EditBox field(int dx, int dy, int w, String label, int len) {
    EditBox box =
        (EditBox)
            this.m_142416_(
                new EditBox(this.f_96547_, this.x + dx, this.y + dy, w, 15, Client.text(label)));
    box.m_94199_(len);
    return box;
  }

  protected void m_7856_() {
    this.x = (this.f_96543_ - 306) / 2;
    this.y = (this.f_96544_ - 216) / 2;
    this.search = this.field(9, 29, 156, "搜索", 100);
    this.search.m_257771_(Client.text("搜索名称或注册名"));
    if (this.effects) {
      this.pins = new EffectPins((List<? extends String>) Pages.PINNED_EFFECTS.get());
      this.pin = this.button(175, 7, 50, "置顶", this::togglePin);
      this.pin.m_257544_(Tooltip.m_257550_(Client.text("正面效果优先，右键可在组内置顶多个效果")));
    }

    this.filter =
        this.button(
            this.effects ? 228 : 175,
            7,
            this.effects ? 69 : 122,
            "",
            () ->
                commitThen(
                    () -> {
                      if (this.effects) {
                        this.activeOnly = !this.activeOnly;
                        this.refreshList();
                      } else {
                        this.send(PlayerEdits.Op.LIST, 0.0, 0);
                      }
                    }));
    this.minus = this.button(175, 78, 18, "-", () -> this.step(-1));
    this.number = this.field(197, 79, 78, "数值", 24);
    this.plus = this.button(279, 78, 18, "+", () -> this.step(1));
    this.duration = this.field(176, 116, 120, "持续秒数", 9);
    this.duration.m_94153_(s -> s.matches("[0-9]*"));
    this.limit =
        this.button(
            236,
            97,
            61,
            "限时",
            () -> {
              this.infinite = !this.infinite;
              dirty = true;
              this.update();
            });
    this.apply = this.button(175, 140, 59, "应用", this::apply);
    this.other =
        this.button(
            238,
            140,
            59,
            this.effects ? "移除" : "还原",
            () -> this.send(this.effects ? PlayerEdits.Op.REMOVE : PlayerEdits.Op.RESET, 0.0, 0));
    this.button(175, 184, 122, "完成", () -> commitThen(this::m_7379_));
    FieldChanges.listen(number, () -> dirty = true);
    FieldChanges.listen(duration, () -> dirty = true);
    FieldChanges.listen(
        search,
        () ->
            commitThen(
                () -> {
                  if (this.picker != null) {
                    this.picker.list.filter(search.m_94155_());
                    if (this.picker.list.selected == null) {
                      this.load();
                    }

                    this.update();
                    m_7522_(search);
                  }
                }));
    this.m_264313_(this.search);
    this.refreshList();
    if (!this.effects && this.token == 0) {
      this.send(PlayerEdits.Op.LIST, 0.0, 0);
    }
  }

  static MobEffect effect(String key) {
    return (MobEffect) ForgeRegistries.MOB_EFFECTS.getValue(new ResourceLocation(key));
  }

  String selected() {
    return this.picker != null && this.picker.list.selected != null
        ? this.picker.list.selected.id()
        : "";
  }

  MobEffectInstance active(String id) {
    if (this.effects && !id.isEmpty() && this.f_96541_.f_91074_ != null) {
      MobEffect e = effect(id);
      return e == null ? null : this.f_96541_.f_91074_.m_21124_(e);
    } else {
      return null;
    }
  }

  boolean instant() {
    return this.effects && !this.selected().isEmpty() && effect(this.selected()).m_8093_();
  }

  String translated(String key) {
    if (key.equals("pocketpages:current_health")) {
      return "当前生命";
    } else {
      ResourceLocation id = new ResourceLocation(key);
      Attribute type = this.effects ? null : (Attribute) ForgeRegistries.ATTRIBUTES.getValue(id);
      if (!this.effects && type == null) {
        return id.m_135815_();
      } else {
        String lang = this.effects ? effect(key).m_19481_() : type.m_22087_();
        String name = Component.m_237115_(lang).getString();
        return lang.equals(name) ? id.m_135815_() : name;
      }
    }
  }

  Set<MobEffect> activeKeys() {
    return this.f_96541_.f_91074_ == null ? Set.of() : this.f_96541_.f_91074_.m_21221_().keySet();
  }

  void togglePin() {
    if (this.effects && this.token == 0 && !this.selected().isEmpty()) {
      String id = this.selected();
      List<String> next = this.pins.toggled(id);
      Pages.PINNED_EFFECTS.set(next);
      Pages.PINNED_EFFECTS.save();
      this.pins = new EffectPins(next);
      this.refreshList(true);
      if (this.pins.has(id)) {
        this.picker.list.scrollTo(0);
      }

      this.failed = false;
      this.message = this.pins.has(id) ? "已置顶" : "已取消置顶";
    }
  }

  void refreshList() {
    this.refreshList(false);
  }

  void refreshList(boolean preserveInput) {
    String keep = this.selected();
    int first = this.picker == null ? 0 : this.picker.list.first;
    ArrayList<Choices.Entry> entries = new ArrayList<>();
    Set<String> beneficial = new HashSet<>();
    if (this.effects) {
      this.visibleEffects = this.activeOnly ? Set.copyOf(this.activeKeys()) : Set.of();

      for (ResourceLocation id : ForgeRegistries.MOB_EFFECTS.getKeys()) {
        String k = id.toString();
        if (k.length() <= 256 && (!this.activeOnly || this.active(k) != null)) {
          MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(id);
          if (effect != null && effect.m_19486_()) beneficial.add(k);
          entries.add(new Choices.Entry(k, this.translated(k)));
        }
      }
    } else {
      for (String k : this.values.keySet()) {
        entries.add(new Choices.Entry(k, this.translated(k)));
      }
    }

    if (this.effects) {
      entries.sort(ChoiceOrder.effects(beneficial, this.pins));
    } else {
      entries.sort(
          Comparator.<Choices.Entry>comparingInt(
                  e -> {
                    int i = FIRST.indexOf(e.id());
                    return i < 0 ? FIRST.size() + (e.id().startsWith("minecraft:") ? 0 : 1) : i;
                  })
              .thenComparing(Choices.Entry::name)
              .thenComparing(Choices.Entry::id));
    }

    Choices list = new Choices(entries);
    this.picker = new Picker(this.x + 9, this.y + 52, list);
    this.picker.pins = this.pins;
    list.filter(this.search.m_94155_());
    list.restoreSelection(keep, first);
    list.scrollTo(first);
    if (preserveInput && !keep.isEmpty() && keep.equals(this.selected())) {
      this.update();
    } else {
      this.load();
    }
  }

  static String fmt(double n) {
    if (n == (long) n && Math.abs(n) < 1.0E17) {
      return Long.toString((long) n);
    } else {
      return n == (float) n ? Float.toString((float) n) : Double.toString(n);
    }
  }

  void load() {
    this.message = "";
    String key = this.selected();
    if (key.isEmpty()) {
      this.number.m_94144_("");
      this.duration.m_94144_("");
    } else if (this.effects) {
      MobEffectInstance cur = this.active(key);
      this.number.m_94144_(
          instantInputs.getOrDefault(key, cur == null ? "1" : cur.m_19564_() + 1 + ""));
      this.infinite = cur != null && cur.m_267577_();
      this.duration.m_94144_(
          cur != null && !this.infinite ? PlayerRules.seconds(cur.m_19557_()) + "" : "300");
    } else {
      this.number.m_94144_(fmt(this.values.get(key).base()));
    }

    dirty = false;
    this.update();
  }

  void update() {
    boolean chosen = !this.selected().isEmpty();
    boolean free = this.token == 0;
    boolean timed = this.effects && chosen && !this.instant();
    this.limit.f_93624_ = this.duration.f_93624_ = timed;
    this.duration.m_94186_(timed && !this.infinite && free);
    this.limit.f_93623_ = timed && free;
    this.limit.m_93666_(Client.text(this.infinite ? "§e无限" : "限时"));
    this.number.m_94186_(free && chosen);
    this.minus.f_93623_ = this.plus.f_93623_ = this.apply.f_93623_ = free && chosen;
    this.other.f_93623_ =
        free && chosen && (!this.effects || timed || this.active(this.selected()) != null);
    this.filter.f_93623_ = free;
    if (this.effects) {
      this.pin.f_93623_ = free && chosen;
      this.pin.m_93666_(Client.text(this.pins.has(this.selected()) ? "§e取消置顶" : "置顶"));
    }

    this.filter.m_93666_(
        Client.text(this.effects ? (this.activeOnly ? "显示全部效果" : "只看已生效") : "刷新人物数值"));
    this.other.m_93666_(
        Client.text(
            this.effects
                ? "移除"
                : (this.selected().equals("pocketpages:current_health") ? "回满" : "还原")));
    this.apply.m_93666_(
        Client.text(
            this.instant()
                ? "触发"
                : (this.effects && this.active(this.selected()) == null ? "添加" : "应用")));
  }

  void step(int dir) {
    if (!this.selected().isEmpty()) {
      try {
        PlayerEdits.Stat stat = this.values.get(this.selected());
        double inc = this.selected().equals("minecraft:generic.movement_speed") ? 0.01 : 1.0;
        double value = Double.parseDouble(this.number.m_94155_()) + dir * inc;
        if (inc != 1.0) {
          value = Math.round(value * 10000.0) / 10000.0;
        }

        double low = this.effects ? 1.0 : stat.low();
        double high = this.effects ? (this.instant() ? 8 : 128) : stat.high();
        this.number.m_94144_(fmt(Math.max(low, Math.min(high, value))));
      } catch (NumberFormatException var11) {
        this.load();
      }
    }
  }

  void error(String reason) {
    this.failed = true;
    this.message = reason;
  }

  void apply() {
    if (!this.selected().isEmpty()) {
      try {
        double v = Double.parseDouble(this.number.m_94155_());
        if (this.effects) {
          if (!PlayerRules.level(v, this.instant())) {
            this.error(this.instant() ? "等级需为 1 至 8" : "等级需为 1 至 128");
            return;
          }

          int sec =
              this.instant()
                  ? 1
                  : (this.infinite ? -1 : Integer.parseInt(this.duration.m_94155_()));
          if (!PlayerRules.duration(sec)) {
            this.error("请检查持续秒数");
            return;
          }

          this.send(PlayerEdits.Op.ADD, v, sec);
        } else {
          PlayerEdits.Stat stat = this.values.get(this.selected());
          if (!PlayerRules.inRange(v, stat.low(), stat.high())) {
            this.error("数值超出范围");
            return;
          }

          this.send(PlayerEdits.Op.SET, v, 0);
        }
      } catch (NumberFormatException var4) {
        this.error("请输入有效数字");
      }
    }
  }

  void send(PlayerEdits.Op op, double v, int sec) {
    if (this.token == 0 && (op == PlayerEdits.Op.LIST || !this.selected().isEmpty())) {
      this.token = ++sequence;
      this.deadline = Util.m_137550_() + 8000L;
      Pages.NET.sendToServer(new PlayerEdits.Request(this.token, op, this.selected(), v, sec));
      this.message = "";
      this.update();
    }
  }

  public boolean m_7933_(int key, int scan, int mods) {
    return this.token != 0 && key != 256 ? true : super.m_7933_(key, scan, mods);
  }

  public boolean m_5534_(char c, int mods) {
    return this.token != 0 || super.m_5534_(c, mods);
  }

  public void m_86600_() {
    this.search.m_94120_();
    this.number.m_94120_();
    this.duration.m_94120_();
    if (this.token == 0) {
      if (this.effects && this.activeOnly && !this.visibleEffects.equals(this.activeKeys())) {
        this.refreshList(true);
      } else if (this.effects
          && !this.selected().isEmpty()
          && this.other.f_93623_ != (!this.instant() || this.active(this.selected()) != null)) {
        this.update();
      }
    } else {
      PlayerEdits.Reply answer = PlayerEdits.reply;
      if (answer != null && answer.token() == this.token) {
        this.token = 0;
        Runnable next = afterSave;
        afterSave = null;
        if (!answer.error().isEmpty()) {
          this.error(answer.error());
          this.update();
          return;
        }

        if (!this.effects) {
          this.values.clear();

          for (PlayerEdits.Stat stat : answer.values()) {
            this.values.put(stat.key(), stat);
          }
        }

        if (instant()) instantInputs.put(selected(), number.m_94155_());
        this.refreshList();
        this.failed = false;
        this.message = "已更新";
        if (next != null) next.run();
      } else if (Util.m_137550_() > this.deadline) {
        this.token = 0;
        afterSave = null;
        this.error("请求超时，请重新核对");
        this.update();
      }
    }
  }

  public boolean m_6375_(double mx, double my, int b) {
    if (this.token != 0) {
      return true;
    } else if (b == 1 && this.effects && this.picker.contains(mx, my)) {
      Choices.Entry target = this.picker.at(mx, my);
      if (target != null) {
        choose(target.id(), true);
      }

      return true;
    } else if (b == 0 && this.picker.contains(mx, my)) {
      if (mx >= this.picker.x + 156 - 7) {
        this.picker.dragging = true;
        this.picker.drag(my);
      } else {
        Choices.Entry entry = this.picker.at(mx, my);
        if (entry != null) {
          choose(entry.id(), false);
        }
      }

      return true;
    } else {
      return super.m_6375_(mx, my, b);
    }
  }

  public boolean m_7979_(double mx, double my, int b, double dx, double dy) {
    if (this.picker.dragging && b == 0) {
      this.picker.drag(my);
      return true;
    } else {
      return super.m_7979_(mx, my, b, dx, dy);
    }
  }

  public boolean m_6348_(double mx, double my, int b) {
    this.picker.dragging = false;
    return super.m_6348_(mx, my, b);
  }

  public boolean m_6050_(double mx, double my, double delta) {
    if (this.token != 0) {
      return true;
    } else if (this.picker.contains(mx, my)) {
      this.picker.list.scrollTo(this.picker.list.first - (int) Math.signum(delta));
      return true;
    } else {
      return super.m_6050_(mx, my, delta);
    }
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    Client.dismiss(this);
  }

  void line(GuiGraphics g, String s, int dy, int color) {
    g.m_280056_(
        this.f_96547_, this.f_96547_.m_92834_(s, 122), this.x + 175, this.y + dy, color, false);
  }

  public void m_88315_(GuiGraphics g, int mx, int my, float t) {
    this.m_280273_(g);
    Ui.panel(g, this.x, this.y, 306, 216);
    g.m_280056_(
        this.f_96547_,
        this.f_96539_.getString() + "  " + this.picker.list.matches.size(),
        this.x + 9,
        this.y + 11,
        3355443,
        false);
    this.picker.emptyMessage =
        !this.picker.list.entries.isEmpty()
            ? "无匹配项"
            : (this.effects && this.activeOnly
                ? "暂无生效效果"
                : (!this.effects && this.token != 0
                    ? "正在读取人物属性…"
                    : (this.effects ? "暂无可用效果" : "暂无可用属性")));
    this.picker.draw(g, this.f_96547_, mx, my);
    if (this.effects) {
      for (int i = 0; i < 8; i++) {
        Choices.Entry e = this.picker.list.row(i);
        if (e != null && this.active(e.id()) != null) {
          g.m_280509_(
              this.picker.x,
              this.picker.y + i * 19,
              this.picker.x + 2,
              this.picker.y + (i + 1) * 19 - 1,
              -8323168);
        }
      }
    }

    Choices.Entry entry = this.picker.list.selected;
    int ink = 4210752;
    this.line(
        g,
        entry != null
            ? entry.name()
            : (!this.picker.list.matches.isEmpty()
                ? "请从左侧选择"
                : (this.activeOnly && this.picker.list.entries.isEmpty() ? "可切回全部效果" : "")),
        32,
        2105376);
    if (entry != null && this.effects) {
      MobEffectInstance cur = this.active(entry.id());
      String state =
          cur == null
              ? "未生效"
              : "等级 "
                  + (cur.m_19564_() + 1)
                  + " · "
                  + (cur.m_267577_() ? "无限" : PlayerRules.seconds(cur.m_19557_()) + " 秒");
      this.line(g, this.instant() ? "瞬时效果" : state, 48, 2250104);
      this.line(g, this.instant() ? "等级 1 至 8" : "等级 1 至 128", 64, ink);
      if (this.instant()) {
        this.line(g, "点击触发，立即生效", 105, 8992032);
      } else {
        this.line(g, this.infinite ? "重生保留，移除后取消" : "持续秒数", 101, ink);
      }
    } else if (entry != null) {
      PlayerEdits.Stat stat = this.values.get(entry.id());
      this.line(g, "实际值  " + fmt(stat.effective()), 48, 2250104);
      this.line(g, this.selected().equals("pocketpages:current_health") ? "当前生命" : "基础值", 64, ink);
      this.line(
          g,
          (this.selected().equals("pocketpages:current_health") ? "上限  " : "默认  ")
              + fmt(stat.normal()),
          100,
          ink);
      this.line(
          g,
          stat.low() == -Double.MAX_VALUE
              ? "有限数值"
              : "范围  " + fmt(stat.low()) + " ～ " + fmt(stat.high()),
          112,
          ink);
      if (!this.selected().equals("pocketpages:current_health")) {
        this.line(
            g,
            "穿戴加成  " + (stat.worn() > 0.0 ? "+" : "") + fmt(stat.worn()),
            124,
            stat.worn() == 0.0 ? ink : 1400889);
      }
    }

    this.line(
        g,
        this.token != 0 ? "同步中…" : dirty && !instant() && !failed ? "切换条目时自动保存" : this.message,
        166,
        this.failed ? 10035746 : 1663274);
    super.m_88315_(g, mx, my, t);
    Choices.Entry over = this.picker.at(mx, my);
    if (over != null) {
      ArrayList<Component> tip = new ArrayList<>();
      tip.add(Client.text(over.name()));
      tip.add(Client.text("§7" + over.id()));
      if (this.effects) {
        tip.add(Client.text(this.pins.has(over.id()) ? "§e右键取消置顶" : "§e右键置顶"));
      }

      g.m_280666_(this.f_96547_, tip, mx, my);
    }
  }
}
