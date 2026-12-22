package dev.pages;

import java.util.function.IntConsumer;

final class Stroke {
  static void trace(double x, double y, double toX, double toY, Stroke.Hit hit, IntConsumer visit) {
    int steps =
        Math.min(
            8192, Math.max(1, (int) Math.ceil(Math.max(Math.abs(toX - x), Math.abs(toY - y)))));
    int previous = -1;

    for (int i = 0; i <= steps; i++) {
      int id = hit.at(x + (toX - x) * i / steps, y + (toY - y) * i / steps);
      if (id >= 0 && previous != id) {
        visit.accept(id);
      }

      previous = id;
    }
  }

  interface Hit {
    int at(double var1, double var3);
  }
}
