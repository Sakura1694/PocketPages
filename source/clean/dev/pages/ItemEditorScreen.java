package dev.pages;

import static dev.pages.Client.*;

import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

final class ItemEditorScreen extends PanelHost {
  final Screen parent;
  final int index;
  final int mx;
  final int my;
  ItemStack stack;
  final EditSession session = new EditSession();
  boolean saved;
  String quantityMessage = "";
  int mode;
  int part;
  int left;
  int top;
  int w;
  int h;
  String error = "";
  EditBox value;
  EditBox query;
  EditBox seconds;
  Runnable afterSave;
  final StringBuilder queuedText = new StringBuilder();
  boolean queueInput;
  static final int CONSUME = 6, ENDLESS = 9;
  Checkbox skip;
  Picker picker;
  Button submit;
  boolean typedValue;
  boolean unbreakable;
  Button immortal;
  Button existing;
  boolean onlyExisting;
  FormatBar formats;
  final Button[] slots = new Button[7];
  RichBox titleBox;
  RichBox lore;
  int request;
  long deadline;
  Pages.Detail detail;
  int lastToken;
  final int source = Pages.shown;
  static final String[] parts = new String[] {"主手", "副手", "脚部", "腿部", "胸部", "头部", "穿戴即生效"};

  // Defer the navigation, not the write. A failed write must leave the original row editable.
  void commitThen(Runnable next) {
    if (session.busy()) return;
    if (picker == null || !typedValue || picker.list.selected == null) {
      next.run();
      return;
    }
    apply(false);
    if (session.busy()) afterSave = next;
    else m_7522_(value);
  }

  void select(Choices.Entry entry) {
    int pos = picker.list.matches.indexOf(entry);
    if (pos < 0) return;
    picker.list.selected = picker.list.matches.get(pos);
    int mask = picker.present.getOrDefault(entry.id(), 0);
    if (mode == 3 && mask != 0 && (mask & 1 << part) == 0) {
      part = Integer.numberOfTrailingZeros(mask);
      refreshSlot();
    }
    loadValue();
  }

  void changePart(int n) {
    part = n;
    refreshSlot();
    int first = picker.list.first;
    Choices.Entry selected = picker.list.selected;
    picker.prioritize(part);
    filterPicker();
    if (selected != null) picker.list.restoreSelection(selected.id(), first);
    else picker.list.scrollTo(first);
    loadValue();
  }

  void inputState() {
    boolean chosen = picker.list.selected != null;
    submit.f_93623_ = chosen;
    value.m_94186_(chosen);
    if (seconds != null) seconds.m_94186_(chosen && !picker.instant());
    if (!chosen) {
      value.m_94144_("");
      if (seconds != null) seconds.m_94144_("");
      typedValue = false;
    }
  }

  void filterPicker() {
    this.picker.list.filter(
        this.query.m_94155_(), e -> !this.onlyExisting || this.picker.present.containsKey(e.id()));
    this.picker.emptyMessage = this.onlyExisting ? "没有符合的已有条目" : "无匹配项";
    inputState();
  }

  void resetPicker() {
    String title =
        mode == CONSUME ? "清除本模组添加的全部食用或药水效果？" : this.mode == 2 ? "清除这件物品的全部附魔？" : "清除本模组添加的全部属性？";
    open(
        new ConfirmScreen(
            yes -> {
              back();
              if (yes
                  && this.f_96541_.f_91080_ == this
                  && !this.session.busy()
                  && ItemStack.m_41728_(this.stack, this.live())) {
                int token = this.session.start(false, Util.m_137550_());
                this.lastToken = token;
                this.submit.f_93623_ = false;
                this.error = "";
                this.saved = false;
                Pages.NET.sendToServer(
                    new Pages.Action(
                        mode == CONSUME
                            ? "resetConsume"
                            : this.mode == 2 ? "resetEnchant" : "resetAttr",
                        this.index,
                        this.check(),
                        "",
                        0.0,
                        0,
                        token,
                        this.menu(),
                        this.source));
              }
            },
            Client.text(title),
            Client.text(
                mode == CONSUME
                    ? "保留原有效果和其他模组添加的效果。"
                    : this.mode == 2 ? "包括原有附魔，确认后可立即撤回。" : "包含各生效位置的加成，保留装备基础属性。")));
  }

  String total() {
    return this.detail != null ? this.detail.count() : Integer.toString(this.stack.m_41613_());
  }

  int menu() {
    return Client.menuId((AbstractContainerScreen<?>) this.parent);
  }

  boolean equipment() {
    return this.index >= 36 && this.index <= 40;
  }

  boolean box() {
    return this.index >= 256;
  }

  ItemStack live() {
    if (this.detail != null) {
      return this.detail.item();
    } else {
      return this.box()
          ? ((AbstractContainerScreen) this.parent).m_6262_().m_38853_(this.index - 256).m_7993_()
          : this.f_96541_.f_91074_.m_150109_().m_8020_(this.index);
    }
  }

  int cell() {
    return this.detail != null
        ? this.detail.cell()
        : (this.index >= 9 && !this.equipment() && !this.box()
            ? Rows.logical(this.index, Pages.firstRow)
            : this.index);
  }

  void run(String op) {
    if (this.request == 0 && !this.session.busy()) {
      this.request =
          MoveScreen.request(
              op,
              Pages.shown,
              op.equals("move") ? Pages.shown : this.cell(),
              new int[] {this.cell()},
              new int[] {this.batchCheck()},
              this.menu());
      this.deadline = Util.m_137550_() + 8000L;
      this.error = "";
    }
  }

  private boolean management;
  private static final int[] EDIT = {4, 0, 1, 2, 3, 12, 5, 7},
      MANAGE = {11, 6, 8, 9, 10, 13, 14},
      SAFE = {4, 7, 11, 6, 9, 10, 13, 14};

  void menu(int n, String label, boolean active, Runnable action) {
    int[] group = !Pages.cheats ? SAFE : management ? MANAGE : EDIT;
    int pos = 0;
    while (pos < group.length && group[pos] != n) pos++;
    if (pos == group.length) return;
    Button b =
        (Button)
            this.m_142416_(
                Button.m_253074_(Client.text(label), widget -> action.run())
                    .m_252987_(
                        this.left + 6 + pos % 2 * 70,
                        this.top + (Pages.cheats ? 44 : 24) + pos / 2 * 20,
                        68,
                        18)
                    .m_253136_());
    b.f_93623_ =
        active
            && (!this.equipment() || n != 4 && n != 8 && n != 9 && n != 10 && n != 11)
            && (Pages.cheats
                || n == 4
                || n == 6
                || n == 7
                || n == 9
                || n == 10
                || n == 11
                || n == 13
                || n == 14);
  }

  void context(boolean direct, boolean canMove) {
    if (this.stack.m_41619_()) {
      this.m_142416_(
          Button.m_253074_(Client.text("粘贴"), b -> this.run("paste"))
              .m_252987_(this.left + 5, this.top + 23, this.w - 10, 15)
              .m_253136_());
    } else {
      if (Pages.cheats)
        for (int j = 0; j < 2; j++) {
          boolean page = j == 1;
          Button tab =
              m_142416_(
                  Button.m_253074_(
                          Client.text(page ? "管理" : "编辑"),
                          b -> {
                            management = page;
                            m_232761_();
                          })
                      .m_252987_(left + 6 + j * 70, top + 23, 68, 17)
                      .m_253136_());
          tab.f_93623_ = management != page;
        }
      this.menu(0, "数量", true, () -> this.change(1));
      this.menu(1, "附魔", true, () -> this.change(2));
      this.menu(2, "属性", true, () -> this.change(3));
      if (EndlessFood.supports(stack) && stack.m_41776_() <= 0)
        menu(3, EndlessFood.enabled(stack) ? "§2不朽" : "不朽", true, () -> change(ENDLESS));
      else this.menu(3, "耐久", this.stack.m_41776_() > 0, () -> this.change(5));
      this.menu(
          4,
          this.box() ? "取出" : "转移",
          canMove,
          () -> {
            if (this.box()) {
              this.run("move");
            } else {
              open(new MoveScreen(this));
            }
          });
      this.menu(5, "描述", true, () -> this.change(7));
      this.menu(
          6,
          "撤回",
          true,
          () -> {
            this.m_7379_();
            Pages.NET.sendToServer(
                new Pages.Action("manage", 0, this.menu(), "undo", 0.0, Pages.shown));
          });
      this.menu(7, "检测", true, () -> this.change(8));
      this.menu(8, "复制", true, () -> this.run("copy"));
      this.menu(9, "剪切", true, () -> this.run("cut"));
      this.menu(10, "粘贴", Pages.clipboard != 0, () -> this.run("paste"));
      this.menu(
          11,
          "多选",
          this.index >= 0,
          () -> {
            Client.dismiss(this);
            Selection.begin((AbstractContainerScreen<?>) this.parent, this.cell());
          });
      this.menu(12, "效果", ConsumableEffects.supports(stack), () -> change(CONSUME));
      this.menu(
          13,
          direct ? "§e恢复" : "询问",
          direct,
          () -> {
            this.confirmation(false);
            this.change(0);
          });
      this.menu(14, "§c销毁", true, () -> this.change(4));
    }
  }

  ItemEditorScreen(Screen parent, int i, ItemStack stack, int mx, int my) {
    super(Client.text("物品操作"));
    this.parent = parent;
    this.index = i;
    this.stack = stack;
    this.mx = mx;
    this.my = my;
  }

  int amount() {
    return this.stack.m_41613_();
  }

  void change(int n) {
    if (!this.session.busy()) {
      this.saved = false;
      this.typedValue = false;
      this.onlyExisting = false;
      this.picker = null;
      this.mode = n;
      this.error = "";
      if (n == 4 && (Boolean) Pages.SKIP_DELETE.get()) {
        this.delete();
      } else {
        this.m_232761_();
      }
    }
  }

  EditBox field(int x, int y, int width, String initial, String label) {
    EditBox box =
        new EditBox(this.f_96547_, this.left + x, this.top + y, width, 18, Client.text(label));
    box.m_94199_(128);
    box.m_94144_(initial);
    return (EditBox) this.m_142416_(box);
  }

  void confirmation(boolean skipPrompt) {
    Pages.SKIP_DELETE.set(skipPrompt);
    Pages.SKIP_DELETE.save();
  }

  void initMain() {
    boolean direct = (Boolean) Pages.SKIP_DELETE.get();
    boolean selecting = this.mode == 2 || this.mode == 3 || mode == CONSUME;
    boolean resume = selecting && picker != null;
    String previousQuery = resume ? query.m_94155_() : "";
    String previousValue = resume ? value.m_94155_() : "";
    String previousSeconds = resume && seconds != null ? seconds.m_94155_() : "";
    int previousFirst = resume ? picker.list.first : 0;
    Choices.Entry previousEntry = resume ? picker.list.selected : null;
    boolean dirty = resume && typedValue;
    seconds = null;
    this.w =
        this.mode == 0
            ? 150
            : (selecting ? 306 : (this.mode == 8 ? 268 : (this.mode == 7 ? 252 : 226)));
    boolean canMove = this.box() || this.index >= 9 && Pages.SIZE > 1;
    this.h =
        this.mode == 0
            ? (this.stack.m_41619_() ? 54 : (Pages.cheats ? 140 : 120))
            : (selecting
                ? 214
                : (this.mode == 7 ? 222 : (this.mode == 8 ? 176 : (this.mode == 5 ? 136 : 110))));
    if (mode == 5 && EndlessFood.supports(stack)) h += 24;
    this.left =
        this.mode == 0
            ? Math.max(0, Math.min(this.f_96543_ - this.w, this.mx))
            : (this.f_96543_ - this.w) / 2;
    this.top =
        this.mode == 0
            ? Math.max(0, Math.min(this.f_96544_ - this.h, this.my))
            : (this.f_96544_ - this.h) / 2;
    this.saved = false;
    this.typedValue = false;
    this.picker = null;
    this.skip = null;
    if (this.mode == 0) {
      this.context(direct, canMove);
    } else if (mode == ENDLESS) {
      submit =
          (Button)
              m_142416_(Client.button(left + 9, top + 41, w - 18, foodLabel(), this::toggleFood));
      submit.m_257544_(Tooltip.m_257550_(Client.text("切换后立即保存，整组生效。")));
      m_142416_(Client.button(left + 9, top + h - 28, 101, "返回", () -> change(0)));
      m_142416_(Client.button(left + 116, top + h - 28, 101, "完成", this::m_7379_));
    } else if (this.mode == 8) {
      this.m_142416_(
          Client.button(
              this.left + 8, this.top + this.h - 28, this.w - 16, "返回", () -> this.change(0)));
    } else if (this.mode == 7) {
      this.titleBox =
          (RichBox)
              this.m_142416_(
                  new RichBox(
                      this.f_96547_,
                      this.left + 10,
                      this.top + 39,
                      this.w - 20,
                      18,
                      ItemEdits.read(this.stack, true),
                      true,
                      this::edited));
      this.lore =
          (RichBox)
              this.m_142416_(
                  new RichBox(
                      this.f_96547_,
                      this.left + 10,
                      this.top + 75,
                      this.w - 20,
                      51,
                      ItemEdits.read(this.stack, false),
                      false,
                      this::edited));
      this.formats =
          new FormatBar(this.titleBox, this.lore, this.left + 10, this.top + 131, this::edited);
      this.formats.widgets(
          x$0 -> {
            Button var10000 = (Button) this.m_142416_(x$0);
          });
      this.actions(10, this.h - 28, 74, 79);
      this.m_264313_(this.titleBox);
    } else if (selecting) {
      this.picker =
          mode == CONSUME
              ? Picker.food(left + 9, top + 52)
              : new Picker(this.left + 9, this.top + 52, this.mode == 2);
      this.query = this.field(9, 28, 156, previousQuery, "搜索");
      this.picker.inspect(this.stack);
      this.picker.prioritize(this.part);
      this.query.m_257771_(Client.text("名称、拼音或 ID"));
      this.value = this.field(175, 75, 121, "1", this.mode != 3 ? "等级" : "加成");
      this.value.m_94199_(24);
      this.typedValue = false;
      FieldChanges.listen(value, this::edited);
      if (mode == CONSUME) {
        seconds = field(175, 120, 121, "300", "持续时间（秒）");
        seconds.m_94199_(9);
        FieldChanges.listen(seconds, this::edited);
      }
      if (this.mode == 3) {
        for (int i = 0; i < 7; i++) {
          int n = i;
          this.slots[i] =
              (Button)
                  this.m_142416_(
                      Button.m_253074_(Client.text(parts[i]), b -> commitThen(() -> changePart(n)))
                          .m_252987_(
                              this.left + 174 + i % 3 * 42,
                              this.top + 118 + i / 3 * 17,
                              i == 6 ? 124 : 40,
                              16)
                          .m_253136_());
          if (i == 6) {
            this.slots[i].m_257544_(Tooltip.m_257550_(Client.text("穿在护甲或支持的饰品槽中生效，卸下移除")));
          }
        }

        this.refreshSlot();
      }

      this.actions(174, 185, 40, 42);
      this.submit.f_93623_ = false;
      this.existing =
          (Button)
              this.m_142416_(
                  Button.m_253074_(
                          Client.text(this.onlyExisting ? "显示全部" : "当前已有"),
                          b ->
                              commitThen(
                                  () -> {
                                    this.onlyExisting = !this.onlyExisting;
                                    b.m_93666_(Client.text(this.onlyExisting ? "显示全部" : "当前已有"));
                                    this.filterPicker();
                                  }))
                      .m_252987_(this.left + 174, this.top + 42, 72, 15)
                      .m_253136_());
      Button clear =
          (Button)
              this.m_142416_(
                  Button.m_253074_(Client.text("重置"), b -> this.resetPicker())
                      .m_252987_(this.left + 248, this.top + 42, 50, 15)
                      .m_253136_());
      clear.m_257544_(
          Tooltip.m_257550_(
              Client.text(
                  mode == CONSUME
                      ? "只移除由分页背包添加的效果"
                      : this.mode == 2 ? "清除该物品全部附魔" : "清除本模组添加的全部属性加成")));
      FieldChanges.listen(
          query,
          () -> {
            saved = false;
            error = "";
            commitThen(
                () -> {
                  filterPicker();
                  m_7522_(query);
                });
          });
      this.filterPicker();
      if (resume) {
        picker.list.scrollTo(previousFirst);
        if (previousEntry != null) {
          picker.list.selected =
              picker.list.matches.stream()
                  .filter(e -> e.id().equals(previousEntry.id()))
                  .findFirst()
                  .orElse(null);
          inputState();
          if (picker.list.selected != null) {
            value.m_94144_(previousValue);
            if (seconds != null) seconds.m_94144_(previousSeconds);
            typedValue = dirty;
          }
        }
      }
      this.m_264313_(this.query);
    } else if (this.mode != 1 && this.mode != 5) {
      this.skip =
          (Checkbox)
              this.m_142416_(
                  new Checkbox(
                      this.left + 10, this.top + 50, this.w - 20, 20, Client.text("不再询问"), false));
      this.m_142416_(
          Client.button(
              this.left + 8, this.top + this.h - 28, 101, "确认销毁", () -> this.apply(false)));
      this.m_142416_(
          Client.button(this.left + 117, this.top + this.h - 28, 101, "返回", () -> this.change(0)));
    } else {
      this.value =
          this.field(
              10,
              41,
              this.w - 20,
              this.mode == 5 ? this.stack.m_41776_() - this.stack.m_41773_() + "" : "",
              this.mode == 5 ? "耐久" : "数量");
      if (this.mode == 5) {
        this.unbreakable = this.stack.m_41782_() && this.stack.m_41783_().m_128471_("Unbreakable");
        this.m_142416_(
            Client.button(
                this.left + 9,
                this.top + 65,
                101,
                "修复",
                () -> {
                  this.value.m_94144_(Integer.toString(this.stack.m_41776_()));
                  this.apply(false);
                }));
        this.immortal =
            (Button)
                this.m_142416_(
                    Client.button(
                        this.left + 116,
                        this.top + 65,
                        101,
                        this.immortalLabel(),
                        () -> {
                          if (!PlayerRules.validRemaining(
                              this.stack.m_41776_(), this.value.m_94155_())) {
                            this.error = "请先输入有效耐久";
                          } else if (this.f_96541_.f_91074_ != null
                              && ItemStack.m_41728_(this.stack, this.live())) {
                            this.unbreakable = !this.unbreakable;
                            this.immortal.m_93666_(Client.text(this.immortalLabel()));
                            this.edited();
                            this.apply(false);
                          } else {
                            this.error = "物品已变化，请重新打开";
                          }
                        }));
        if (EndlessFood.supports(stack))
          m_142416_(Client.button(left + 9, top + 89, w - 18, "食用不朽设置", () -> change(ENDLESS)));
        this.immortal.m_257544_(Tooltip.m_257550_(Client.text("切换后立即保存，开启时正常使用不损耗耐久")));
      }

      if (this.mode == 1) {
        this.value.m_94199_(Integer.MAX_VALUE);
        this.value.m_94153_(s -> s.matches("[0-9]*"));
        this.value.m_94144_(this.total());
      }

      FieldChanges.listen(value, this::edited);
      this.m_264313_(this.value);
      this.actions(8, this.h - 28, 68, 71);
    }
  }

  String immortalLabel() {
    return this.unbreakable ? "不朽 · §a开" : "不朽 · 关";
  }

  void actions(int x, int y, int width, int step) {
    this.submit =
        (Button)
            this.m_142416_(
                Client.button(this.left + x, this.top + y, width, "应用", () -> this.apply(false)));
    this.m_142416_(
        Client.button(
            this.left + x + step, this.top + y, width, "返回", () -> commitThen(() -> change(0))));
    this.m_142416_(
        Client.button(
            this.left + x + step * 2,
            this.top + y,
            width,
            "完成",
            () -> {
              if (this.typedValue) {
                this.apply(true);
              } else {
                this.m_7379_();
              }
            }));
  }

  void edited() {
    this.typedValue = true;
    this.saved = false;
    this.error = "";
  }

  void refreshSlot() {
    for (int i = 0; i < this.slots.length; i++) {
      this.slots[i].f_93623_ = i != this.part;
    }
  }

  void loadValue() {
    inputState();
    if (this.picker.list.selected != null) {
      this.error = "";
      if (seconds != null)
        seconds.m_94144_(picker.instant() ? "" : Integer.toString(picker.effectValue().seconds()));
      this.value.m_94144_(this.picker.current(this.stack, this.part));
      this.typedValue = false;
      this.m_7522_(this.value);
      this.value.m_94201_();
      this.value.m_94208_(0);
      this.submit.f_93623_ = true;
    }
  }

  void apply(boolean finish) {
    if (!this.session.busy()) {
      if (this.mode == 4) {
        if (this.skip.m_93840_()) {
          this.confirmation(true);
        }

        this.delete();
      } else if (this.picker == null || this.picker.list.selected != null) {
        double v;
        int duration = 1;
        try {
          v = this.mode != 1 && this.mode != 7 ? Double.parseDouble(this.value.m_94155_()) : 0.0;
          if (mode == CONSUME && v != 0 && !picker.instant())
            duration = Integer.parseInt(seconds.m_94155_().strip());
        } catch (NumberFormatException var7) {
          this.error = "请输入数字";
          return;
        }

        if (mode == CONSUME && !ConsumableEffects.valid(v, duration, picker.instant())) {
          error =
              picker.instant()
                  ? "等级需为 0 至 8"
                  : !PlayerRules.duration(duration) ? "请输入正整数秒或 -1" : "等级需为 0 至 128";
          return;
        }
        if (Double.isFinite(v)
            && (this.mode != 1 || StackSize.parse(this.value.m_94155_()) > 0)
            && (this.mode != 5
                || PlayerRules.durability(
                    this.stack.m_41776_(), v, this.unbreakable ? "on" : "off"))
            && (this.mode != 2 || !(v < 0.0) && !(v > 255.0) && v == (int) v)
            && (this.mode != 3 || !(Math.abs(v) > 1024.0))) {
          String id = this.picker == null ? "" : this.picker.list.selected.id();
          if (id.length() > 256) {
            this.error = "注册名过长";
          } else if (this.f_96541_.f_91074_ != null
              && ItemStack.m_41728_(this.stack, this.live())) {
            String op =
                switch (this.mode) {
                  case 1 -> "count";
                  case 2 -> "enchant";
                  case CONSUME -> "consume";
                  default -> "attribute";
                  case 5 -> "durability";
                  case 7 -> "describe";
                };
            if (this.mode == 5) {
              id = this.unbreakable ? "on" : "off";
            }

            if (this.mode == 1) {
              id = Long.toString(StackSize.parse(value.m_94155_()));
            }

            if (this.mode == 7) {
              id = this.formats.packet();
            }

            sendEdit(
                op, id, v, mode == CONSUME ? duration : this.mode == 7 ? 0 : this.part, finish);
          } else {
            this.saved = false;
            this.error = "物品已变化，请重新打开";
          }
        } else {
          this.error = "超出范围或格式错误";
        }
      }
    }
  }

  private void sendEdit(String op, String id, double value, int part, boolean finish) {
    int token = session.start(finish, Util.m_137550_());
    error = "";
    saved = false;
    submit.f_93623_ = false;
    lastToken = token;
    Pages.NET.sendToServer(
        new Pages.Action(op, index, check(), id, value, part, token, menu(), source));
  }

  String foodLabel() {
    return EndlessFood.enabled(stack) ? "不朽 · §a开" : "不朽 · 关";
  }

  void toggleFood() {
    if (session.busy()) return;
    if (f_96541_.f_91074_ == null
        || !ItemStack.m_41728_(stack, live())
        || !EndlessFood.supports(stack)) {
      error = "物品已变化，请重新打开";
      return;
    }
    sendEdit("endless", EndlessFood.enabled(stack) ? "off" : "on", 0, 0, false);
  }

  int batchCheck() {
    return Pages.fingerprint(this.stack);
  }

  int check() {
    return this.detail == null
        ? Pages.fingerprint(this.stack)
        : Pages.fingerprint(this.stack.m_255036_(this.amount()));
  }

  void delete() {
    Pages.NET.sendToServer(
        new Pages.Action(
            "delete", this.index, this.check(), "", 0.0, this.part, 0, this.menu(), this.source));
    this.m_7379_();
  }

  void tickMain() {
    if (picker != null) {
      query.m_94120_();
      value.m_94120_();
      if (seconds != null) seconds.m_94120_();
    }
    if (this.mode == 7 && this.m_7222_() instanceof RichBox box) {
      this.formats.focus(box);
    }

    if (this.request != 0) {
      if (Pages.receipt != null && Pages.receipt.token() == this.request) {
        this.request = 0;
        this.error = Pages.receipt.error();
        if (this.error.isEmpty()) {
          this.m_7379_();
        }
      } else if (Util.m_137550_() > this.deadline) {
        this.request = 0;
        this.error = "超时，请核对";
      }
    } else if (this.session.busy() && this.f_96541_.f_91074_ != null) {
      ItemStack live = this.live();
      EditSession.Result result =
          this.session.poll(Pages.lastReply, Pages.fingerprint(live), Util.m_137550_());
      if (result != EditSession.Result.WAIT) {
        this.submit.f_93623_ = this.picker == null || this.picker.list.selected != null;
        if (this.mode == 5
            && result != EditSession.Result.SAVED
            && result != EditSession.Result.FINISHED) {
          this.unbreakable =
              this.stack.m_41782_() && this.stack.m_41783_().m_128471_("Unbreakable");
          this.immortal.m_93666_(Client.text(this.immortalLabel()));
        }

        Runnable next = afterSave;
        afterSave = null;
        String buffered = queuedText.toString();
        queuedText.setLength(0);
        queueInput = false;
        switch (result) {
          case SAVED:
          case FINISHED:
            this.stack = live.m_41777_();
            this.saved = true;
            this.typedValue = false;
            if (this.picker != null) {
              picker.inspect(stack);
              if (onlyExisting) picker.list.retainVisible(e -> picker.present.containsKey(e.id()));
              loadValue();
              saved = true;
              if (next != null && result == EditSession.Result.SAVED) {
                next.run();
                if (picker != null && picker.list.selected != null && !buffered.isEmpty()) {
                  value.m_94144_(buffered);
                  edited();
                  value.m_94201_();
                }
                break;
              }
            }

            if (mode == 1) {
              long extra = StackSize.parse(value.m_94155_()) - amount();
              quantityMessage = extra > 0 ? "本格 " + amount() + " 个，另分放 " + extra + " 个" : "已保存";
              value.m_94144_(Integer.toString(amount()));
              typedValue = false;
              saved = true;
            }

            if (this.mode == 5 && this.immortal != null) {
              this.unbreakable =
                  this.stack.m_41782_() && this.stack.m_41783_().m_128471_("Unbreakable");
              this.immortal.m_93666_(Client.text(this.immortalLabel()));
            }

            if (mode == ENDLESS) {
              submit.m_93666_(Client.text(foodLabel()));
              break;
            }
            if (result == EditSession.Result.FINISHED) {
              this.m_7379_();
            } else if (this.mode == 7) {
              this.m_7522_(this.formats.box());
            } else if (picker == null || picker.list.selected != null) {
              this.m_7522_(this.value);
              this.value.m_94201_();
              this.value.m_94208_(0);
            }
            break;
          case CHANGED:
            this.error = "物品已变化，请重新打开";
            break;
          case REJECTED:
            this.error =
                Pages.lastReply.reason().isEmpty() ? "未保存，请检查物品" : Pages.lastReply.reason();
            break;
          case TIMEOUT:
            this.error = "等待超时，请核对物品";
        }
      }
    }
  }

  void drawStatus(GuiGraphics g, int x, int y) {
    if (this.session.busy()) {
      g.m_280056_(this.f_96547_, "正在保存…", x, y, 4210752, false);
    } else if (!this.error.isEmpty()) {
      g.m_280056_(this.f_96547_, this.error, x, y, 10027008, false);
    } else if (picker != null && typedValue) {
      g.m_280056_(this.f_96547_, "切换条目时自动保存", x, y, 0x405c46, false);
    } else if (this.saved) {
      g.m_280056_(this.f_96547_, mode == 1 ? quantityMessage : "已保存", x, y, 1663274, false);
    }
  }

  boolean keyMain(int key, int scan, int mods) {
    if (picker != null
        && !session.busy()
        && (key == 257 || key == 335)
        && (m_7222_() == value || seconds != null && m_7222_() == seconds)) {
      apply(false);
      return true;
    }
    return (this.request != 0 || this.session.busy()) && key != 256
        ? true
        : super.keyMain(key, scan, mods);
  }

  boolean typeMain(char c, int mods) {
    if (queueInput && session.busy() && queuedText.length() < 24 && "0123456789.-+".indexOf(c) >= 0)
      queuedText.append(c);
    if (request != 0 || session.busy()) return true;
    boolean accepted = super.typeMain(c, mods);
    if (accepted
        && picker != null
        && picker.list.selected != null
        && (m_7222_() == value || seconds != null && m_7222_() == seconds)) edited();
    return accepted;
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    Client.dismiss(this);
  }

  boolean clickMain(double x, double y, int b) {
    if (this.request != 0 || this.session.busy()) {
      if (picker != null && b == 0 && session.busy() && afterSave == null) {
        Choices.Entry row = picker.at(x, y);
        if (row != null && row != picker.list.selected) {
          afterSave = () -> select(row);
          queueInput = true;
        }
      }
      return true;
    } else if (x < this.left || y < this.top || x >= this.left + this.w || y >= this.top + this.h) {
      this.m_7379_();
      return true;
    } else if (this.picker != null && b == 0 && this.picker.contains(x, y)) {
      if (x >= this.picker.x + 156 - 7) {
        this.picker.dragging = true;
        this.picker.drag(y);
      } else {
        Choices.Entry entry = this.picker.at(x, y);
        if (entry != null) {
          if (entry == picker.list.selected) {
            m_7522_(value);
            value.m_94201_();
            value.m_94208_(0);
          } else {
            commitThen(() -> select(entry));
            queueInput = session.busy();
          }
        }
      }

      return true;
    } else {
      int before = this.mode;
      boolean handled = super.clickMain(x, y, b);
      if (this.mode != before && this.f_96541_.f_91080_ == this) {
        this.m_7522_(
            (GuiEventListener)
                (this.picker != null
                    ? this.query
                    : (this.mode == 7
                        ? this.titleBox
                        : (this.mode != 1 && this.mode != 5 ? null : this.value))));
      }

      if (this.mode == 7 && this.f_96541_.f_91080_ == this) {
        if (this.m_7222_() instanceof RichBox box) {
          this.formats.focus(box);
        } else if (y >= this.top + 131 && y < this.top + 179) {
          this.m_7522_(this.formats.box());
        }
      }

      return handled;
    }
  }

  boolean dragMain(double x, double y, int b, double dx, double dy) {
    if (this.picker != null && this.picker.dragging && b == 0) {
      this.picker.drag(y);
      return true;
    } else {
      return super.dragMain(x, y, b, dx, dy);
    }
  }

  boolean releaseMain(double x, double y, int b) {
    if (this.picker != null) {
      this.picker.dragging = false;
    }

    return super.releaseMain(x, y, b);
  }

  boolean scrollMain(double x, double y, double delta) {
    if (this.picker != null && this.picker.contains(x, y)) {
      this.picker.list.scrollTo(this.picker.list.first - (int) Math.signum(delta));
      return true;
    } else {
      return super.scrollMain(x, y, delta);
    }
  }

  void drawPicker(GuiGraphics g, int mx, int my) {
    this.picker.draw(g, this.f_96547_, mx, my);
    int x = this.left + 175;
    int y = this.top;
    Choices.Entry selected = this.picker.list.selected;
    String title = mode == CONSUME ? "效果" : this.mode == 2 ? "附魔" : "属性";
    g.m_280056_(
        this.f_96547_,
        title + " · " + this.picker.list.matches.size() + " 项",
        x,
        y + 10,
        4210752,
        false);
    g.m_280056_(
        this.f_96547_,
        selected == null ? "请点击左侧列表" : this.f_96547_.m_92834_(selected.name(), 121),
        x,
        y + 31,
        2105376,
        false);
    g.m_280056_(
        this.f_96547_,
        mode == CONSUME
            ? (picker.instant() ? "等级  0 至 8" : "等级  0 至 128")
            : this.mode == 2 ? "等级  0 至 255" : "加成  -1024 至 1024",
        x,
        y + 60,
        4210752,
        false);
    String help = mode == CONSUME ? "等级填 0 移除本项" : this.mode == 2 ? "填 0 移除附魔" : "填 0 移除本项加成";
    if (selected != null && this.mode == 3 && this.part < 6) {
      Attribute attr =
          (Attribute) ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation(selected.id()));
      EquipmentSlot loc = EquipmentSlot.values()[this.part];
      if (this.stack.m_41638_(loc).get(attr).stream()
          .anyMatch(m -> !m.m_22214_().equals("PocketPages"))) {
        help = "原有效果保留，填追加值";
      }
    }

    g.m_280056_(this.f_96547_, help, x, y + 96, 5263440, false);
    if (this.mode == 3) {
      g.m_280056_(this.f_96547_, "生效位置 · " + parts[this.part], x, y + 107, 4210752, false);
    }

    if (mode == CONSUME) {
      g.m_280056_(
          f_96547_, picker.instant() ? "瞬时效果，无需设置时间" : "持续时间（秒）", x, y + 108, 4210752, false);
      g.m_280056_(
          f_96547_, picker.instant() ? "每次使用触发一次" : "填 -1 表示无限", x, y + 141, 5263440, false);
    }
    if (mode == CONSUME) g.m_280056_(f_96547_, "保留物品自带效果", x, y + 155, 0x405c46, false);
    this.drawStatus(g, x, y + 170);
  }

  String directWarning() {
    return Pages.SKIP_DELETE.get() ? "恢复销毁前询问" : "";
  }

  void detection(GuiGraphics g, int x, int y) {
    String id = PageFilter.keyOf(stack);
    var match = Classifier.explain(stack, Pages.categories);
    String label = match.type() == 0 ? "未分类" : Pages.categories.name(match.type());
    String reason = match.reason();
    g.m_280056_(
        this.f_96547_,
        this.f_96547_.m_92834_("存入分类  " + label, this.w - 18),
        x + 9,
        y + 28,
        2377056,
        false);
    g.m_280056_(
        this.f_96547_, this.f_96547_.m_92834_(id, this.w - 18), x + 9, y + 43, 3355443, false);
    g.m_280056_(
        this.f_96547_,
        this.f_96547_.m_92834_("依据  " + reason, this.w - 18),
        x + 9,
        y + 59,
        2512439,
        false);
    List<String> tags = this.stack.m_204131_().map(t -> t.f_203868_().toString()).sorted().toList();
    g.m_280056_(this.f_96547_, "物品标签  " + tags.size(), x + 9, y + 78, 4473924, false);

    for (int i = 0; i < Math.min(4, tags.size()); i++) {
      g.m_280056_(
          this.f_96547_,
          this.f_96547_.m_92834_(tags.get(i), this.w - 18),
          x + 9,
          y + 92 + i * 12,
          4473924,
          false);
    }
  }

  void drawMain(GuiGraphics g, int mx, int my, float partial) {
    // Forge already offsets this layer. Keep the panel below deferred widget tooltips.
    int x = this.left;
    int y = this.top;
    Ui.panel(g, x, y, this.w, this.h);
    g.m_280480_(this.stack, x + 6, y + (this.mode == 0 ? 4 : 6));
    g.m_280056_(
        this.f_96547_,
        this.f_96547_.m_92834_(
            this.stack.m_41619_() ? "空格" : this.stack.m_41786_().getString(),
            this.picker == null ? this.w - 34 : 136),
        x + 27,
        y + 10,
        4210752,
        false);
    if (this.mode == 4) {
      g.m_280137_(
          this.f_96547_, "销毁这组物品（" + this.total() + " 个）？", x + this.w / 2, y + 31, 16733525);
    }

    if (this.mode == 0) {
      String info =
          this.request != 0
              ? "处理中…"
              : (!this.error.isEmpty()
                  ? this.error
                  : (this.saved
                      ? "已修复"
                      : (Pages.clipboard != 0
                          ? (Pages.clipboard < 0 ? "剪切 " : "复制 ") + Math.abs(Pages.clipboard) + " 格"
                          : this.directWarning())));
      g.m_280056_(
          this.f_96547_,
          this.f_96547_.m_92834_(info, this.w - 10),
          x + 6,
          y + this.h - 12,
          this.error.isEmpty() ? 2377056 : 10035746,
          false);
    }

    if (this.mode == 8) {
      this.detection(g, x, y);
    }

    if (mode == ENDLESS) {
      g.m_280056_(f_96547_, "正常获得食用或饮用效果，数量保持不变", x + 10, y + 27, 4210752, false);
      drawStatus(g, x + 10, y + h - 40);
    }

    if (this.mode == 1 || this.mode == 5 || this.mode == 7) {
      String hint =
          this.mode == 5
              ? "剩余耐久  1 – " + this.stack.m_41776_()
              : (this.mode == 7 ? "自定义名称" : box() ? "目标总数 · 超出部分分放到本容器" : "目标总数 · 超出部分分放到背包页");
      if (this.mode == 7) {
        g.m_280056_(this.f_96547_, "物品描述 · 拖选改字，未选时改当前行", x + 10, y + 62, 4210752, false);
      }

      g.m_280056_(this.f_96547_, hint, x + 10, y + 27, 4210752, false);
      this.drawStatus(g, x + 10, y + this.h - 40);
    }

    if (this.picker != null) {
      this.drawPicker(g, mx, my);
    }

    widgets(g, mx, my, partial);
    if (this.mode == 7) {
      this.formats.draw(g);
    }

    if (this.picker != null) {
      Choices.Entry entry = this.picker.at(mx, my);
      if (entry != null
          && !picker.bookTooltip(g, f_96547_, entry, stack, value.m_94155_(), mx, my)) {
        g.m_280666_(
            this.f_96547_,
            List.of(Client.text(entry.name()), Client.text("§7" + entry.id())),
            mx,
            my);
      }
    }
  }
}
