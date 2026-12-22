package dev.pages;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.StringJoiner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Component.Serializer;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

final class ItemEdits {
  static final int LIMIT = 1500;
  static final int[] COLORS =
      new int[] {
        0, 170, 43520, 43690, 11141120, 11141290, 16755200, 11184810, 5592405, 5592575, 5635925,
        5636095, 16733525, 16733695, 16777045, 16777215
      };
  static final String[] FONTS = new String[] {"default", "uniform", "alt", "illageralt"};

  static String plain(String json) {
    try {
      MutableComponent line = Serializer.m_130701_(json);
      return line == null ? "" : line.getString();
    } catch (RuntimeException var2) {
      return json;
    }
  }

  static String lore(ItemStack stack) {
    CompoundTag display = stack.m_41737_("display");
    if (display == null) {
      return "";
    } else {
      ListTag tags = display.m_128437_("Lore", 8);
      StringJoiner lines = new StringJoiner("\n");

      for (int i = 0; i < tags.size(); i++) {
        lines.add(plain(tags.m_128778_(i)));
      }

      return lines.toString();
    }
  }

  static int readStyle(Component c) {
    return c == null ? 0 : readStyle(c.m_7383_());
  }

  static int readStyle(Style s) {
    int code = 0;

    for (int i = 0; i < 16; i++) {
      if (s.m_131135_() != null && s.m_131135_().m_131265_() == COLORS[i]) {
        code = i + 1;
      }
    }

    for (int ix = 0; ix < 4; ix++) {
      if (s.m_131192_().toString().equals("minecraft:" + FONTS[ix])) {
        code |= ix << 5;
      }
    }

    return code
        | (s.m_131154_() ? 128 : 0)
        | (s.m_131161_() ? 256 : 0)
        | (s.m_131171_() ? 512 : 0)
        | (s.m_131168_() ? 1024 : 0)
        | (s.m_131176_() ? 2048 : 0);
  }

  static Component styled(String value, int code) {
    MutableComponent line = Component.m_237113_(value);
    if (code == 0) {
      return line;
    } else {
      Style style =
          Style.f_131099_
              .m_131150_(new ResourceLocation("minecraft", FONTS[code >> 5 & 3]))
              .m_131136_((code & 128) != 0)
              .m_131155_((code & 256) != 0)
              .m_131162_((code & 512) != 0)
              .m_178522_((code & 1024) != 0)
              .m_178524_((code & 2048) != 0);
      if ((code & 31) != 0) {
        style = style.m_178520_(COLORS[(code & 31) - 1]);
      }

      return line.m_6270_(style);
    }
  }

  static RichText read(ItemStack stack, boolean name) {
    RichText out =
        new RichText(name ? (stack.m_41788_() ? stack.m_41786_().getString() : "") : lore(stack));
    if (name) {
      if (stack.m_41788_()) {
        load(out, 0, stack.m_41786_());
      }
    } else {
      CompoundTag display = stack.m_41737_("display");
      if (display != null) {
        ListTag tags = display.m_128437_("Lore", 8);
        int pos = 0;

        for (int i = 0; i < tags.size(); i++) {
          String json = tags.m_128778_(i);

          try {
            load(out, pos, Serializer.m_130701_(json));
          } catch (RuntimeException var9) {
          }

          pos += plain(json).length() + 1;
        }
      }
    }

    return out;
  }

  static void load(RichText target, int start, Component c) {
    if (c != null) {
      int[] index = new int[] {start};
      c.m_7451_(
          (style, str) -> {
            int code = readStyle(style);
            if (code != 0 || !style.equals(Style.f_131099_)) {
              code |= 4096;
            }

            for (int i = 0; i < str.length() && index[0] < target.styles.length; i++) {
              target.styles[index[0]++] = code;
            }

            return Optional.empty();
          },
          Style.f_131099_);
    }
  }

  static Component line(RichText data, int lo, int hi) {
    MutableComponent result = Component.m_237119_();
    int start = lo;

    while (start < hi) {
      int end = start + 1;
      int code = data.styles[start];

      while (end < hi && data.styles[end] == code) {
        end++;
      }

      result.m_7220_(styled(data.text.substring(start, end), code));
      start = end;
    }

    return result;
  }

  static boolean same(RichText a, RichText b, int start, int end) {
    return end <= a.text.length() && end <= b.text.length()
        ? a.text.regionMatches(start, b.text, start, end - start)
            && Arrays.equals(a.styles, start, end, b.styles, start, end)
        : false;
  }

  static boolean describe(ItemStack item, String input, int ignored) {
    RichText[] values = RichText.decode(input);
    if (values == null) {
      return false;
    } else {
      RichText title = values[0];
      RichText body = values[1];
      RichText oldTitle = read(item, true);
      RichText oldBody = read(item, false);
      if (title.text.isBlank()) {
        item.m_41787_();
      } else if (title.text.length() != oldTitle.text.length()
          || !same(title, oldTitle, 0, title.text.length())) {
        item.m_41714_(line(title, 0, title.text.length()));
      }

      CompoundTag display = item.m_41698_("display");
      ListTag before = display.m_128437_("Lore", 8);
      ListTag next = new ListTag();
      int index = 0;
      int offset = 0;
      if (!body.text.isEmpty()) {
        for (String part : body.text.split("\n", -1)) {
          int end = offset + part.length();
          if (index < before.size()
              && part.equals(plain(before.m_128778_(index)))
              && same(body, oldBody, offset, end)) {
            next.add(before.get(index).m_6426_());
          } else {
            String json = Serializer.m_130703_(line(body, offset, end));
            if (json.getBytes(StandardCharsets.UTF_8).length > 60000) {
              return false;
            }

            next.add(StringTag.m_129297_(json));
          }

          index++;
          offset = end + 1;
        }
      }

      if (next.isEmpty()) {
        display.m_128473_("Lore");
      } else {
        display.m_128365_("Lore", next);
      }

      if (display.m_128456_()) {
        item.m_41749_("display");
      }

      return true;
    }
  }
}
