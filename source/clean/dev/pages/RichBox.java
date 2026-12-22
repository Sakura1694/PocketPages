package dev.pages;

import net.minecraft.SharedConstants;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractScrollWidget;
import net.minecraft.client.gui.components.MultilineTextField;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;

final class RichBox extends AbstractScrollWidget {
  final RichBox.Field field;
  final RichText data;
  final Font font;
  final boolean title;
  boolean selecting;

  RichBox(Font font, int x, int y, int w, int h, RichText data, boolean title, Runnable dirty) {
    super(x, y, w, h, Client.text(title ? "自定义名称" : "物品描述"));
    this.font = font;
    this.title = title;
    this.data = data;
    this.field = new RichBox.Field(font, w - 9);
    this.field.m_240162_(title ? 128 : 1500);
    this.field.m_239677_(data.text);
    this.field.m_239919_(
        v -> {
          data.replace(v, this.field.m_239456_());
          dirty.run();
        });
    this.field.m_239257_(
        () -> {
          int py = this.field.m_239268_() * 9;
          if (py < this.m_239030_()) {
            this.m_240206_(py);
          } else if (py + 9 > this.m_239030_() + this.f_93619_ - 8.0) {
            this.m_240206_(py + 17 - this.f_93619_);
          }
        });
  }

  public void m_168797_(NarrationElementOutput o) {
    this.m_168802_(o);
  }

  protected int m_239019_() {
    return this.field == null ? 9 : this.field.m_239340_() * 9;
  }

  protected double m_239725_() {
    return 9.0;
  }

  void seek(double x, double y, boolean extend) {
    this.field.m_239950_(extend);
    this.field.m_239578_(x - this.m_252754_() - 4.0, y - this.m_252907_() - 4.0 + this.m_239030_());
    this.field.m_239950_(false);
  }

  public boolean m_6375_(double x, double y, int button) {
    if (button == 0 && this.m_5953_(x, y) && x < this.m_252754_() + this.f_93618_) {
      this.seek(x, y, Screen.m_96638_());
      this.selecting = true;
      return true;
    } else {
      return super.m_6375_(x, y, button);
    }
  }

  public boolean m_7979_(double x, double y, int button, double dx, double dy) {
    if (button == 0 && this.selecting) {
      this.seek(x, y, true);
      return true;
    } else {
      return super.m_7979_(x, y, button, dx, dy);
    }
  }

  public boolean m_6348_(double x, double y, int b) {
    this.selecting = false;
    return super.m_6348_(x, y, b);
  }

  public boolean m_7933_(int key, int scan, int mods) {
    if (!this.m_93696_()) {
      return false;
    } else if (!this.title || key != 257 && key != 335) {
      if (this.title && Screen.m_96630_(key)) {
        this.field.m_240015_(
            Minecraft.m_91087_().f_91068_.m_90876_().replace('\n', ' ').replace('\r', ' '));
        return true;
      } else {
        return this.field.m_239711_(key);
      }
    } else {
      return true;
    }
  }

  public boolean m_5534_(char c, int mods) {
    if (this.m_93696_() && SharedConstants.m_136188_(c)) {
      this.field.m_240015_(String.valueOf(c));
      return true;
    } else {
      return false;
    }
  }

  protected void m_239197_(GuiGraphics g, int mx, int my, float tick) {
    int x = this.m_252754_() + 4;

    for (int i = 0; i < this.field.m_239340_(); i++) {
      int y = this.m_252907_() + 4 + i * 9;
      if (!(y - this.m_239030_() < this.m_252907_() - 9)
          && !(y - this.m_239030_() > this.m_252907_() + this.f_93619_)) {
        int lo = this.field.lineStart(i);
        int hi = this.field.lineEnd(i);
        int a = Math.max(lo, this.field.start());
        int b = Math.min(hi, this.field.end());
        if (a < b) {
          g.m_280509_(
              x + this.font.m_92895_(this.data.text.substring(lo, a)),
              y - 1,
              x + this.font.m_92895_(this.data.text.substring(lo, b)),
              y + 9,
              -13280364);
        }

        int start = lo;

        while (start < hi) {
          int end = start + 1;
          int style = this.data.styles[start];

          while (end < hi && this.data.styles[end] == style) {
            end++;
          }

          int col = style & 31;
          g.m_280056_(
              this.font,
              this.data.text.substring(start, end),
              x + this.font.m_92895_(this.data.text.substring(lo, start)),
              y,
              col == 0 ? -2039584 : 0xFF000000 | ItemEdits.COLORS[col - 1],
              false);
          start = end;
        }

        if (this.m_93696_() && i == this.field.m_239268_() && Util.m_137550_() / 400L % 2L == 0L) {
          start =
              x
                  + this.font.m_92895_(
                      this.data.text.substring(
                          lo, Math.max(lo, Math.min(hi, this.field.m_239456_()))));
          g.m_280509_(start, y - 1, start + 1, y + 9, -1118482);
        }
      }
    }
  }

  static class Field extends MultilineTextField {
    Field(Font font, int w) {
      super(font, w);
    }

    int start() {
      return this.m_239982_().f_238590_();
    }

    int end() {
      return this.m_239982_().f_238654_();
    }

    int lineStart(int i) {
      return this.m_239144_(i).f_238590_();
    }

    int lineEnd(int i) {
      return this.m_239144_(i).f_238654_();
    }
  }
}
