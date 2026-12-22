package dev.pages;

final class PlayerRules {
  static final int MAX_SECONDS = 107374182;

  static boolean duration(int seconds) {
    return seconds == -1 || seconds > 0 && seconds <= 107374182;
  }

  static int ticks(int seconds) {
    if (!duration(seconds)) {
      throw new IllegalArgumentException("duration");
    } else {
      return seconds == -1 ? -1 : seconds * 20;
    }
  }

  static boolean level(double n, boolean instant) {
    return n >= 1.0 && n <= (instant ? 8 : 128) && n == (int) n;
  }

  static boolean inRange(double n, double min, double max) {
    return Double.isFinite(n) && n >= min && n <= max;
  }

  static boolean durability(int max, double remaining, String flag) {
    return inRange(remaining, 1.0, max)
        && remaining == (int) remaining
        && (flag.equals("on") || flag.equals("off"));
  }

  static boolean validRemaining(int max, String input) {
    try {
      return durability(max, Double.parseDouble(input), "off");
    } catch (NumberFormatException var3) {
      return false;
    }
  }

  static int seconds(int ticks) {
    return ticks < 0 ? -1 : 1 + (Math.max(1, ticks) - 1) / 20;
  }
}
