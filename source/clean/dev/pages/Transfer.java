package dev.pages;

import java.util.function.IntUnaryOperator;

final class Transfer {
  static int[] plan(int end, int count, int cap, boolean allowEmpty, IntUnaryOperator read) {
    if (count > 0 && cap > 0) {
      int[] result = new int[end];
      int left = count;

      for (int i = 9; i < end && left > 0; i++) {
        int here = read.applyAsInt(i);
        if (here == 0 && allowEmpty) {
          result[i] = -1;
        }

        if (here > 0 && here < cap) {
          int put = Math.min(left, cap - here);
          result[i] = here + put;
          left -= put;
        }
      }

      for (int i = 9; i < end; i++) {
        if (result[i] < 0) {
          result[i] = Math.min(left, cap);
          left -= result[i];
        }
      }

      return left == 0 ? result : null;
    } else {
      return null;
    }
  }

  static boolean valid(
      int size, int active, int first, int expected, int offset, int dest, int slot) {
    return active == expected
        && first == offset
        && dest >= 0
        && dest < size
        // Only the cursor is external to the page. Moving a page cell to itself is unsafe.
        && (slot == -1 || dest != active && slot >= 9 && slot < 36);
  }
}
