package dev.pages;

import java.util.BitSet;
import java.util.function.IntConsumer;

/** Direction never changes until release, even when dragging across another inventory. */
final class SwipePath {
  private final BitSet seen = new BitSet();
  private final int region;
  private double x, y;

  SwipePath(double x, double y, boolean box) {
    this(x, y, box ? BoxGrid.BASE : 9);
  }

  private static int region(int id) {
    return id < 9 ? 0 : id < BoxGrid.BASE ? 1 : 2;
  }

  SwipePath(double x, double y, int start) {
    this.x = x;
    this.y = y;
    region = region(start);
  }

  void move(double toX, double toY, Stroke.Hit hit, IntConsumer visit) {
    Stroke.trace(
        x,
        y,
        toX,
        toY,
        hit,
        id -> {
          if (id >= 0 && region(id) == region && !seen.get(id)) {
            seen.set(id);
            visit.accept(id);
          }
        });
    x = toX;
    y = toY;
  }
}
