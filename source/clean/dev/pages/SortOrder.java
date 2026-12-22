package dev.pages;

final class SortOrder {
  static final String[] KEYS = new String[] {"分类", "模组", "数量", "耐久", "稀有"};
  static final int NORMAL = 0;
  static final int COLUMNS = 5;
  static final int ROWS = 10;

  static boolean valid(int mode) {
    return mode >= 0 && mode < 15;
  }

  static int normalize(int mode) {
    return valid(mode) ? mode : 0;
  }

  static int key(int mode) {
    return normalize(mode) % KEYS.length;
  }

  static int layout(int mode) {
    return normalize(mode) - key(mode);
  }

  static boolean columns(int mode) {
    return layout(mode) == 5;
  }

  static int withKey(int mode, int key) {
    return layout(mode) + key;
  }

  static int withLayout(int mode, int layout) {
    return key(mode) + layout;
  }

  static String label(int mode) {
    return KEYS[key(mode)]
        + " · "
        + switch (layout(mode)) {
          case 5 -> "按列";
          case 10 -> "按行";
          default -> "普通";
        };
  }

  static int cell(int offset, int rows, int mode) {
    return cell(offset, rows, 9, mode);
  }

  static int cell(int offset, int rows, int width, int mode) {
    return columns(mode) ? offset % rows * width + offset / rows : offset;
  }

  static double remaining(int damage, int max, boolean unbreakable) {
    if (max <= 0) {
      return -1.0;
    } else {
      return unbreakable ? 2.0 : Math.max(0.0, Math.min(1.0, 1.0 - (double) damage / max));
    }
  }
}
