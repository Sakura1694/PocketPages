package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;

final class MoveScreen extends Screen {
  private static int sequence;
  final Selection batch;
  final ItemEditorScreen editor;
  final int source = Pages.shown;
  final int offset = Pages.firstRow;
  int x;
  int y;
  int request;
  int start = this.source / 32 * 32;
  long deadline;
  String error = "";

  static int send(int container, int source, int offset, int slot, ItemStack item, int dest) {
    int id = ++sequence;
    Pages.NET.sendToServer(
        new Pages.Move(id, container, source, offset, slot, Pages.fingerprint(item), dest));
    return id;
  }

  static int request(String op, int source, int dest, int[] ids, int[] checks, int menu) {
    int id = ++sequence;
    Pages.NET.sendToServer(new Operations.Request(id, op, source, dest, ids, checks, menu));
    return id;
  }

  MoveScreen(ItemEditorScreen editor) {
    super(Client.text("转移"));
    this.editor = editor;
    this.batch = null;
  }

  MoveScreen(Selection batch) {
    super(Client.text("转移"));
    this.batch = batch;
    this.editor = null;
  }

  protected void m_7856_() {
    this.x = (this.f_96543_ - 300) / 2;
    this.y = (this.f_96544_ - 226) / 2;

    for (int j = 0; j < 32 && j < Pages.SIZE - this.start; j++) {
      int i = this.start + j;
      String name = Pages.labels.get(i).name();
      String label = name.isBlank() ? Pages.pageName(i) : i + 1 + " " + name;
      Button b =
          (Button)
              this.m_142416_(
                  Button.m_253074_(
                          Client.text(this.f_96547_.m_92834_(label, 62)), widget -> this.move(i))
                      .m_252987_(this.x + 9 + j % 4 * 71, this.y + 42 + j / 4 * 19, 69, 18)
                      .m_253136_());
      b.f_93623_ = (i != this.source || this.batch != null && this.batch.box) && this.request == 0;
      b.m_257544_(Tooltip.m_257550_(Client.text(Pages.pageName(i))));
    }

    if (Pages.SIZE > 32) {
      EditBox number =
          (EditBox)
              this.m_142416_(
                  new EditBox(this.f_96547_, this.x + 55, this.y + 201, 69, 16, Client.text("页码")));
      number.m_94199_(10);
      number.m_94153_(v -> v.matches("[0-9]*"));
      number.m_257771_(Client.text("输入页码"));
      this.m_142416_(
          Client.button(
              this.x + 129,
              this.y + 199,
              40,
              "定位",
              () -> {
                if (this.request == 0) {
                  try {
                    int to = Integer.parseInt(number.m_94155_());
                    if (to >= 1 && to <= Pages.SIZE) {
                      this.start = (to - 1) / 32 * 32;
                      this.error = "";
                      this.m_232761_();
                      return;
                    }
                  } catch (NumberFormatException var3) {
                  }

                  this.error = "页码无效";
                }
              }));
      ((Button)
                  this.m_142416_(
                      Client.button(this.x + 9, this.y + 199, 41, "上组", () -> this.jump(-32))))
              .f_93623_ =
          this.start > 0;
      ((Button)
                  this.m_142416_(
                      Client.button(this.x + 173, this.y + 199, 41, "下组", () -> this.jump(32))))
              .f_93623_ =
          Pages.SIZE - this.start > 32;
    }

    ((Button) this.m_142416_(Client.button(this.x + 222, this.y + 199, 68, "返回", this::m_7379_)))
            .f_93623_ =
        this.request == 0;
  }

  void jump(int step) {
    if (this.request == 0) {
      this.start =
          (int) Math.max(0L, Math.min((Pages.SIZE - 1) / 32L * 32L, (long) this.start + step));
      this.m_232761_();
    }
  }

  public boolean m_6050_(double mx, double my, double delta) {
    this.jump(delta > 0.0 ? -32 : 32);
    return true;
  }

  void move(int dest) {
    if (this.request == 0 && (dest != this.source || this.batch != null && this.batch.box)) {
      if (this.batch != null) {
        this.request = this.batch.send("move", dest);
      } else if (this.editor.detail != null) {
        this.request =
            request(
                "move",
                this.source,
                dest,
                new int[] {this.editor.cell()},
                new int[] {this.editor.batchCheck()},
                this.editor.menu());
      } else {
        this.request =
            send(
                this.editor.menu(),
                this.source,
                this.offset,
                this.editor.index,
                this.editor.stack,
                dest);
      }

      this.deadline = Util.m_137550_() + 5000L;
      this.m_232761_();
    }
  }

  public void m_86600_() {
    if (this.request != 0) {
      if (Pages.receipt != null && Pages.receipt.token() == this.request) {
        if (Pages.receipt.error().isEmpty()) {
          if (this.batch != null) {
            Client.dismiss(this);
            this.batch.onClose();
          } else {
            editor.back();
            this.editor.m_7379_();
          }

          return;
        }

        this.error = Pages.receipt.error();
      } else {
        if (Util.m_137550_() <= this.deadline) {
          return;
        }

        this.error = "请求超时，请核对物品";
      }

      this.request = 0;
      this.m_232761_();
    }
  }

  public boolean m_7043_() {
    return false;
  }

  public void m_7379_() {
    if (this.request == 0) {
      if (editor != null) editor.back();
      else Client.dismiss(this);
    }
  }

  public void m_88315_(GuiGraphics g, int mx, int my, float partial) {
    this.m_280273_(g);
    Ui.panel(g, this.x, this.y, 300, 226);
    if (this.batch != null) {
      g.m_280056_(
          this.f_96547_,
          "转移 · 已选 " + this.batch.selected.cardinality() + " 格",
          this.x + 10,
          this.y + 12,
          3355443,
          false);
    } else {
      g.m_280480_(this.editor.stack, this.x + 9, this.y + 8);
      g.m_280056_(
          this.f_96547_,
          "转移 · "
              + this.f_96547_.m_92834_(this.editor.stack.m_41786_().getString(), 136)
              + " ×"
              + this.editor.total(),
          this.x + 31,
          this.y + 12,
          3355443,
          false);
    }

    if (Pages.SIZE <= 32 || this.error.isEmpty() && this.request == 0) {
      g.m_280056_(this.f_96547_, "选择目标页，整格转移，保留当前页", this.x + 10, this.y + 28, 4473924, false);
    }

    String msg = this.request != 0 ? "正在转移…" : (this.error.isEmpty() ? "优先合并同类，跳过锁定格" : this.error);
    if (Pages.SIZE <= 32) {
      g.m_280056_(
          this.f_96547_,
          msg,
          this.x + 9,
          this.y + 205,
          this.error.isEmpty() ? 4210752 : 10035746,
          false);
    } else if (!this.error.isEmpty() || this.request != 0) {
      g.m_280137_(this.f_96547_, msg, this.x + 150, this.y + 28, -6741470);
    }

    super.m_88315_(g, mx, my, partial);
  }
}
