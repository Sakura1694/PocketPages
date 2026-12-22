package dev.pages;

import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntConsumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class Selection {
  static Selection active;
  static int sequence;
  final AbstractContainerScreen<?> parent;
  final int page = Pages.shown;
  final int heightRows = Pages.rows;
  final int snapshot;
  final BitSet selected;
  final Map<Integer, ItemStack> boxItems;
  final ItemStack[] hot;
  final int[] hotChecks;
  final int initial;
  int request;
  int button;
  boolean box;
  boolean ready;
  boolean destroying;
  boolean collecting;
  double lastX;
  double lastY;
  long deadline;

  static void begin(AbstractContainerScreen<?> s, int initial) {
    if (s.m_6262_().m_142621_().m_41619_() && !Rails.busy()) {
      if (!Rails.open(s)) {
        Rails.toggle(s);
      }

      Tools.choosing = false;
      Tools.more = false;
      Tools.lockMode = false;
      active = new Selection(s, initial);
    }
  }

  Selection(AbstractContainerScreen<?> s, int initial) {
    this.snapshot = --sequence;
    this.selected = new BitSet();
    this.boxItems = new LinkedHashMap<>();
    this.hot = new ItemStack[9];
    this.hotChecks = new int[9];
    this.button = -1;
    this.parent = s;
    this.initial = initial;
    this.box = initial >= 256 || initial < 0 && Tools.chest(s);
    LocalPlayer player = Minecraft.m_91087_().f_91074_;

    for (int i = 0; i < 9; i++) {
      this.hot[i] =
          PlayerSlots.canTouch(player, i)
              ? player.m_150109_().m_8020_(i).m_41777_()
              : ItemStack.f_41583_;
      this.hotChecks[i] = Pages.fingerprint(this.hot[i]);
    }

    BoxGrid grid = Tools.storage(s);
    if (grid != null) {
      for (Slot slot : grid.cells()) {
        if (!StorageBridge.restricted(slot)) {
          this.boxItems.put(BoxGrid.address(slot), slot.m_7993_().m_41777_());
        }
      }
    }

    Pages.NET.sendToServer(
        new Pages.Action("preview", this.snapshot, 0, "select", Client.menuId(s), this.page));
    this.deadline = Util.m_137550_() + 8000L;
  }

  static void message(String value) {
    Pages.notice = value;
    Pages.revision++;
  }

  void onClose() {
    active = null;
    Rails.refresh();
  }

  void tick(AbstractContainerScreen<?> s) {
    if (s == this.parent
        && Rails.open(s)
        && this.page == Pages.shown
        && this.heightRows == Pages.rows) {
      if (!this.ready) {
        for (int i = 0; i < this.heightRows; i++) {
          Pages.Preview row = Pages.selectionRows[i];
          if (row == null || row.serial() != this.snapshot || row.page() != this.page) {
            if (Util.m_137550_() > this.deadline) {
              message("读取超时，请重试");
              this.onClose();
            }

            return;
          }
        }

        this.ready = true;
        if (this.initial >= 0 && this.eligible(this.initial)) {
          this.selected.set(this.initial);
        }
      }

      if (this.request != 0) {
        if (Pages.receipt != null && Pages.receipt.token() == this.request) {
          this.request = 0;
          if (Pages.receipt.error().isEmpty()) {
            if (!this.collecting) {
              message(
                  this.destroying
                      ? "已销毁 " + this.selected.cardinality() + " 格，可点撤回"
                      : "已处理 " + this.selected.cardinality() + " 格");
            }

            this.onClose();
          } else {
            message(Pages.receipt.error());
          }
        } else if (Util.m_137550_() > this.deadline) {
          message("请求超时，请核对物品");
          this.onClose();
        }
      }
    } else {
      this.onClose();
    }
  }

  ItemStack stack(int id) {
    if (id < 9) {
      return this.hot[id];
    } else {
      return id >= 256
          ? this.boxItems.getOrDefault(id, ItemStack.f_41583_)
          : Pages.selectionRows[id / 9 - 1].items()[id % 9];
    }
  }

  boolean eligible(int id) {
    if (id < 0 || id >= Rows.end(this.heightRows) && id < 256 || this.stack(id).m_41619_()) {
      return false;
    } else if (id >= 256) {
      return Pages.boxId != Client.menuId(this.parent) || !Pages.boxLocks.get(id - 256);
    } else {
      return id < 9 ? true : (Pages.selectionRows[id / 9 - 1].locked() & 1 << id % 9) == 0;
    }
  }

  void each(IntConsumer fn) {
    if (this.box) {
      this.boxItems
          .keySet()
          .forEach(
              idx -> {
                if (this.eligible(idx)) {
                  fn.accept(idx);
                }
              });
    } else {
      for (int id = 0; id < Rows.end(this.heightRows); id++) {
        if (this.eligible(id)) {
          fn.accept(id);
        }
      }
    }
  }

  int hit(Rails.Grid g, double mx, double my) {
    int id = g.cell(mx, my);
    if (id >= 9) {
      return id;
    } else if (g.panel(mx, my)) {
      return -1;
    } else {
      double x = mx - this.parent.getGuiLeft();
      double y = my - this.parent.getGuiTop();

      for (Slot slot : this.parent.m_6262_().f_38839_) {
        if (x >= slot.f_40220_ - 1
            && x < slot.f_40220_ + 17
            && y >= slot.f_40221_ - 1
            && y < slot.f_40221_ + 17
            && slot.m_6659_()) {
          if (Tools.main(slot)) {
            return Rows.logical(slot.getSlotIndex(), Pages.firstRow);
          }

          if (PlayerSlots.belongs(slot, Minecraft.m_91087_().f_91074_)
              && slot.getSlotIndex() >= 0
              && slot.getSlotIndex() < 9) {
            return slot.getSlotIndex();
          }

          if (this.boxItems.containsKey(BoxGrid.address(slot))) {
            return BoxGrid.address(slot);
          }
        }
      }

      return -1;
    }
  }

  void paint(int id) {
    if (this.eligible(id)) {
      if (this.box != id >= 256) {
        if (!this.selected.isEmpty() || this.button == 1) {
          return;
        }

        this.box = !this.box;
      }

      if (this.button == 2) {
        boolean next = !this.selected.get(id);
        this.each(
            i -> {
              if (this.stack(i).m_150930_(this.stack(id).m_41720_())) {
                this.selected.set(i, next);
              }
            });
      } else {
        this.selected.set(id, this.button == 0);
      }
    }
  }

  boolean click(Rails.Grid g, double x, double y, int b) {
    if (this.ready && this.request == 0) {
      int dest = g.tab(x, y);
      if (dest < 0) {
        int id = this.hit(g, x, y);
        if (!g.panel(x, y)
            && this.parent.getSlotUnderMouse() != null
            && this.boxItems.containsKey(BoxGrid.address(this.parent.getSlotUnderMouse()))) {
          id = BoxGrid.address(this.parent.getSlotUnderMouse());
        }

        if (id >= 0 && b >= 0 && b <= 2) {
          this.button = b;
          this.lastX = x;
          this.lastY = y;
          if (!this.selected.isEmpty() && this.box != id >= 256) {
            message("请先清空选择，再切换区域");
            this.button = -1;
          } else {
            this.paint(id);
          }
        }

        return true;
      } else if (b == 1) {
        this.onClose();
        return true;
      } else {
        if (b == 0 && (this.box || dest != this.page)) {
          this.run("move", dest);
        }

        return true;
      }
    } else {
      return true;
    }
  }

  void drag(double x, double y, int b) {
    if (this.button == b && b <= 1 && this.request == 0 && this.ready) {
      Rails.Grid g = Rails.grid(this.parent);
      if (g != null) {
        Stroke.trace(this.lastX, this.lastY, x, y, (mx, my) -> this.hit(g, mx, my), this::paint);
      }

      this.lastX = x;
      this.lastY = y;
    }
  }

  int send(String op, int dest) {
    int[] ids = this.selected.stream().toArray();
    int[] checks = new int[ids.length];

    for (int i = 0; i < ids.length; i++) {
      int id = ids[i];
      checks[i] =
          this.box
              ? Pages.fingerprint(this.stack(id))
              : (id < 9 ? this.hotChecks[id] : Pages.selectionRows[id / 9 - 1].checks()[id % 9]);
    }

    return MoveScreen.request(op, this.page, dest, ids, checks, Client.menuId(this.parent));
  }

  void run(String op, int dest) {
    if (this.selected.isEmpty()) {
      message("请先选择物品");
    } else {
      this.destroying = op.equals("destroy");
      this.collecting = op.equals("collect");
      this.request = this.send(op, dest);
      this.deadline = Util.m_137550_() + 8000L;
    }
  }

  private void confirmDestroy() {
    if (this.selected.isEmpty()) {
      message("请先选择物品");
    } else {
      this.button = -1;
      BitSet chosen = (BitSet) this.selected.clone();
      ConfirmScreen dialog =
          new ConfirmScreen(
              yes -> {
                Minecraft mc = Minecraft.m_91087_();
                Client.dismiss(mc.f_91080_);
                if (yes
                    && active == this
                    && mc.f_91080_ == this.parent
                    && Pages.shown == this.page
                    && this.selected.equals(chosen)) {
                  this.run("destroy", -1);
                }
              },
              Client.text("销毁选中的 " + chosen.cardinality() + " 格物品？"),
              Client.text(this.box ? "将清空所选容器格。锁定格不受影响。" : "将清空所选背包和快捷栏格子。"),
              Client.text("§c确认销毁"),
              Client.text("取消"));
      Client.overlay(dialog);
    }
  }

  void tool(String op) {
    if (this.request == 0) {
      if (op.equals("done")) {
        this.onClose();
      } else if (this.ready) {
        switch (op) {
          case "destroy":
            this.confirmDestroy();
            break;
          case "select":
            this.each(this.selected::set);
            break;
          case "invert":
            this.each(this.selected::flip);
            break;
          case "clear":
            this.selected.clear();
            break;
          case "side":
            this.selected.clear();
            this.box = !this.box;
            break;
          case "exchange":
            this.run(this.box ? "collect" : "store", this.page);
            break;
          case "move":
            if (this.selected.isEmpty()) {
              message("请先选择物品");
            } else if (Pages.SIZE < 2 && !this.box) {
              message("请先增加页数");
            } else {
              Client.overlay(new MoveScreen(this));
            }
            break;
          default:
            this.run(op, -1);
        }
      }
    }
  }

  void mark(GuiGraphics g, int id, int x, int y, int u) {
    if (this.selected.get(id)) {
      g.m_280168_().m_85836_();
      g.m_280168_().m_252880_(0.0F, 0.0F, 260.0F);
      g.m_280509_(x + 1, y + 1, x + u - 1, y + u - 1, 1748937717);
      g.m_280637_(x, y, u, u, -7803393);
      g.m_280168_().m_85849_();
    }
  }
}
