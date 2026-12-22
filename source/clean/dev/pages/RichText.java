package dev.pages;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;

final class RichText {
  String text;
  int[] styles;
  int typing;

  RichText(String text) {
    this.text = text;
    this.styles = new int[text.length()];
  }

  int style(int at) {
    return this.styles.length == 0
        ? this.typing
        : this.styles[Math.min(Math.max(0, at), this.styles.length - 1)];
  }

  void replace(String value, int cursor) {
    int prefix = 0;
    int tail = 0;

    while (prefix < Math.min(Math.min(value.length(), cursor), this.text.length())
        && this.text.charAt(prefix) == value.charAt(prefix)) {
      prefix++;
    }

    while (tail < this.text.length() - prefix
        && tail < value.length() - prefix
        && this.text.charAt(this.text.length() - tail - 1)
            == value.charAt(value.length() - tail - 1)) {
      tail++;
    }

    int[] next = new int[value.length()];
    System.arraycopy(this.styles, 0, next, 0, prefix);
    System.arraycopy(this.styles, this.text.length() - tail, next, value.length() - tail, tail);
    int code =
        prefix != 0 && this.text.charAt(prefix - 1) != '\n' ? this.styles[prefix - 1] : this.typing;
    Arrays.fill(next, prefix, value.length() - tail, code);
    this.styles = next;
    this.text = value;

    for (int i = 1; i < this.styles.length; i++) {
      if (Character.isLowSurrogate(this.text.charAt(i))) {
        this.styles[i] = this.styles[i - 1];
      }
    }
  }

  void paint(int from, int to, int mask, int bits) {
    if (from == to) {
      from = this.text.lastIndexOf(10, from - 1) + 1;
      to = this.text.indexOf(10, to);
      if (to < 0) {
        to = this.text.length();
      }
    }

    if (from > 0 && from < this.text.length() && Character.isLowSurrogate(this.text.charAt(from))) {
      from--;
    }

    if (to < this.text.length() && Character.isLowSurrogate(this.text.charAt(to))) {
      to++;
    }

    this.typing = this.style(from) & ~mask | bits | 4096;

    for (int i = from; i < to; i++) {
      if (this.text.charAt(i) != '\n') {
        this.styles[i] = this.styles[i] & ~mask | bits | 4096;
      }
    }
  }

  static String encode(RichText title, RichText lore) {
    ByteBuffer bytes = ByteBuffer.allocate((title.text.length() + lore.text.length()) * 2);

    for (int code : title.styles) {
      bytes.putShort((short) code);
    }

    for (int code : lore.styles) {
      bytes.putShort((short) code);
    }

    return title.text
        + "\n"
        + lore.text
        + "\u0000"
        + Base64.getEncoder().encodeToString(bytes.array());
  }

  static RichText[] decode(String packet) {
    int mid = packet.indexOf(10);
    int end = packet.indexOf(0);
    if (mid >= 0 && mid <= 128 && end > mid && end - mid - 1 <= 1500 && packet.length() <= 6200) {
      String raw = packet.substring(0, end);
      if (raw.chars().anyMatch(c -> Character.isISOControl(c) && c != 10 || c == 167)) {
        return null;
      } else {
        byte[] bytes;
        try {
          bytes = Base64.getDecoder().decode(packet.substring(end + 1));
        } catch (IllegalArgumentException var13) {
          return null;
        }

        if (bytes.length != 2 * (end - 1)) {
          return null;
        } else {
          ByteBuffer input = ByteBuffer.wrap(bytes);
          RichText[] parts =
              new RichText[] {
                new RichText(raw.substring(0, mid)), new RichText(raw.substring(mid + 1))
              };

          for (RichText part : parts) {
            int i = 0;

            while (i < part.text.length()) {
              int code = input.getShort();
              if (code >= 0 && code <= 8191 && (code & 31) <= 16) {
                if (!Character.isLowSurrogate(part.text.charAt(i))
                    || i != 0 && part.styles[i - 1] == code) {
                  part.styles[i] = code;
                  i++;
                  continue;
                }

                return null;
              }

              return null;
            }
          }

          return parts;
        }
      }
    } else {
      return null;
    }
  }
}
