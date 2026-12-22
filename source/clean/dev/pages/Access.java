package dev.pages;

final class Access {
  static boolean single(boolean cheats, String op) {
    return cheats || "delete".equals(op);
  }

  static boolean batch(boolean cheats, String op, int clip) {
    if (cheats) {
      return true;
    } else {
      return switch (op) {
        case "destroy", "cut", "store", "move", "collect", "sweep" -> true;
        case "paste" -> clip < 0;
        default -> false;
      };
    }
  }
}
