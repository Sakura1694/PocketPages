package dev.pages;

import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

final class FormatBar {
  static final String[] FONTS = new String[] {"默认", "统一", "附魔台", "灾厄村民"};
  static final String[] STYLES = new String[] {"粗体", "斜体", "下划", "删除线", "混淆"};
  static final String[] COLORS =
      new String[] {
        "原色", "黑", "深蓝", "深绿", "湖蓝", "深红", "紫", "金", "灰", "深灰", "蓝", "绿", "青", "红", "粉", "黄", "白"
      };
  final RichBox[] boxes;
  final int x;
  final int y;
  int target;
  final Runnable dirty;
  Button select;
  Button fontButton;
  final Button[] flags = new Button[5];

  FormatBar(RichBox name, RichBox lore, int x, int y, Runnable dirty) {
    this.x = x;
    this.y = y;
    this.dirty = dirty;
    this.boxes = new RichBox[] {name, lore};
  }

  RichBox box() {
    return this.boxes[this.target];
  }

  void focus(RichBox box) {
    this.target = box == this.boxes[0] ? 0 : 1;
    this.refresh();
  }

  int style() {
    return this.box().data.style(this.box().field.start());
  }

  void update(int mask, int bits) {
    RichBox b = this.box();
    b.data.paint(b.field.start(), b.field.end(), mask, bits);
    this.dirty.run();
    this.refresh();
  }

  String packet() {
    return RichText.encode(this.boxes[0].data, this.boxes[1].data);
  }

  void refresh() {
    this.select.m_93666_(Client.text(this.target == 0 ? "编辑名称" : "编辑描述"));
    this.fontButton.m_93666_(Client.text("字体 · " + FONTS[this.style() >> 5 & 3]));

    for (int i = 0; i < 5; i++) {
      this.flags[i].m_93666_(Client.text(((this.style() & 128 << i) != 0 ? "§e" : "") + STYLES[i]));
    }
  }

  void widgets(Consumer<Button> add) {
    add.accept(
        this.select =
            Button.m_253074_(
                    Client.text(""),
                    bx -> {
                      this.target ^= 1;
                      this.refresh();
                    })
                .m_252987_(this.x, this.y, 66, 15)
                .m_253136_());
    add.accept(
        this.fontButton =
            Button.m_253074_(Client.text(""), bx -> this.update(96, this.style() + 32 & 96))
                .m_252987_(this.x + 68, this.y, 100, 15)
                .m_253136_());
    add.accept(
        Button.m_253074_(Client.text("清格式"), bx -> this.update(4095, 0))
            .m_252987_(this.x + 170, this.y, 62, 15)
            .m_253136_());

    for (int i = 0; i < 5; i++) {
      int n = i;
      add.accept(
          this.flags[i] =
              Button.m_253074_(
                      Client.text(""), bx -> this.update(128 << n, ~this.style() & 128 << n))
                  .m_252987_(this.x + i * 47, this.y + 17, 44, 15)
                  .m_253136_());
    }

    for (int i = 0; i <= 16; i++) {
      int n = i;
      Button b =
          Button.m_253074_(Client.text(i == 0 ? "×" : ""), btn -> this.update(31, n))
              .m_252987_(this.x + i * 13, this.y + 34, 13, 13)
              .m_253136_();
      b.m_257544_(Tooltip.m_257550_(Client.text(COLORS[i])));
      add.accept(b);
    }

    this.refresh();
  }

  void draw(GuiGraphics g) {
    this.refresh();
    RichBox b = this.box();
    int start = b.field.start();
    int end = b.field.end();
    if (start == end) {
      start = b.data.text.lastIndexOf(10, start - 1) + 1;
      end = b.data.text.indexOf(10, end);
      if (end < 0) {
        end = b.data.text.length();
      }
    }

    Font font = Minecraft.m_91087_().f_91062_;
    if (start < end) {
      Component line = ItemEdits.line(b.data, start, Math.min(end, start + 48));
      g.m_280509_(this.x + 73, this.y - 107, this.x + 232, this.y - 95, -13553359);
      g.m_280649_(
          font,
          Language.m_128107_().m_5536_(font.m_92854_(line, 154)),
          this.x + 75,
          this.y - 105,
          -1,
          false);
    }

    for (int i = 1; i <= 16; i++) {
      g.m_280509_(
          this.x + i * 13 + 2,
          this.y + 36,
          this.x + i * 13 + 11,
          this.y + 45,
          0xFF000000 | ItemEdits.COLORS[i - 1]);
    }

    g.m_280637_(this.x + (this.style() & 31) * 13, this.y + 34, 13, 13, -10411);
  }
}
