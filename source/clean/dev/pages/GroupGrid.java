package dev.pages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiPredicate;

final class GroupGrid {
  private final int start;
  final int mode;
  private final int lanes;
  private final int length;
  private final int[] slots;
  private int size;
  private final boolean grouped;

  GroupGrid(int start, int rows, int mode) {
    this(start, rows, 9, mode);
  }

  GroupGrid(int start, int rows, int width, int mode) {
    this.mode = SortOrder.normalize(mode);
    this.grouped = SortOrder.layout(mode) != 0;
    this.start = start;
    this.lanes = SortOrder.columns(mode) ? width : rows;
    this.length = rows * width / this.lanes;
    this.slots = new int[rows * width];
    Arrays.fill(this.slots, -1);
  }

  void include(int offset) {
    this.slots[offset] = this.start + this.size++;
  }

  // The writers already follow this page's traversal direction. Keep every item in its
  // assigned page and include bound residents in the same local order as the rest.
  <T> void order(List<T> result, java.util.Comparator<T> comparator) {
    if (size > 1) result.subList(start, start + size).sort(java.util.Comparator.nullsLast(comparator));
  }

  <T> void arrange(List<T> result, BiPredicate<T, T> same) {
    if (this.grouped && this.size >= 2) {
      ArrayList<T> items = new ArrayList<>();

      for (int i = this.start; i < this.start + this.size; i++) {
        if (result.get(i) != null) {
          items.add(result.get(i));
        }
      }

      if (!items.isEmpty()) {
        int bands = Math.max(1, this.length / 3);
        int target = (items.size() - 1) / (this.lanes * bands) + 1;
        int[] order = new int[this.size];
        int count = 0;

        for (int phase = 0; phase < 2; phase++) {
          for (int band = 0; band < bands; band++) {
            int from = band * this.length / bands;
            int to = (band + 1) * this.length / bands;

            for (int lane = 0; lane < this.lanes; lane++) {
              for (int j = from; j < to; j++) {
                int pos = lane * this.length + j;
                if (this.slots[pos] >= 0 && j - from < target == (phase == 0)) {
                  order[count++] = pos;
                }
              }
            }
          }
        }

        for (int ix = this.start; ix < this.start + this.size; ix++) {
          result.set(ix, null);
        }

        int cursor = 0;
        int ix = 0;

        while (ix < items.size()) {
          int end = ix + 1;

          while (end < items.size() && same.test(items.get(ix), items.get(end))) {
            end++;
          }

          while (ix < end) {
            while (cursor < count && this.slots[order[cursor]] < 0) {
              cursor++;
            }

            int pick = order[cursor];
            int best = 0;
            int need = Math.min(this.length, end - ix);
            if (need > 1) {
              for (int jx = cursor; jx < count; jx++) {
                int pos = order[jx];
                int run = 0;

                while (run < need
                    && pos % this.length + run < this.length
                    && this.slots[pos + run] >= 0) {
                  run++;
                }

                if (run > best) {
                  pick = pos;
                  best = run;
                }

                if (best == need) {
                  break;
                }
              }
            }

            for (int jx = 0; jx < Math.max(1, best); jx++) {
              result.set(this.slots[pick + jx], items.get(ix++));
              this.slots[pick + jx] = -1;
            }
          }
        }
      }
    }
  }
}
