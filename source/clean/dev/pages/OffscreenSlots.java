package dev.pages;

import java.util.function.IntPredicate;

final class OffscreenSlots {
  static int find(int rows, boolean current, int first, IntPredicate matches) {
    for (int id = 9; id < Rows.end(rows); id++) {
      if ((!current || Rows.physical(id, first) < 0) && matches.test(id)) {
        return id;
      }
    }

    return -1;
  }

  static int debit(int offered, int current, int before, int after) {
    if (before > 0 && after >= 0 && after < before && offered == current) {
      int removed = before - after;
      return current < removed ? current : current - removed;
    } else {
      return current;
    }
  }
}
