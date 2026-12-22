package dev.pages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;
import java.util.SortedSet;

final class Intake {
  static List<Integer> destinations(
      Directory dir, SortedSet<Integer> used, int current, int category, int budget) {
    ArrayList<Integer> list = new ArrayList<>();
    int[] empty = new int[4];

    for (Entry<Integer, PageDraft.Entry> entry : dir.runs.entrySet()) {
      int start = entry.getKey();
      int end = dir.end(start);
      int rank = rank(entry.getValue().groups(), category);
      for (int page : used.subSet(start, end)) {
        list.add(page);
      }

      for (int n = start; n < end && empty[rank] < budget; n++) {
        if (!used.contains(n)) {
          list.add(n);
          empty[rank] += entry.getValue().rows() * 9;
        }
      }
    }

    list.sort(
        Comparator.<Integer>comparingInt(i -> -rank(dir.get(i).groups(), category))
            .thenComparingInt(i -> i == current ? -1 : i));
    return list;
  }

  static int rank(int mask, int type) {
    if (mask == 0) {
      return 1;
    } else {
      return switch (Categories.rank(mask, type)) {
        case 1 -> 2;
        case 2 -> 3;
        default -> 0;
      };
    }
  }

  static List<Intake.Change> plan(
      Directory dir, List<Integer> pages, int type, int wanted, Intake.Room room) {
    List<Intake.Change> result = new ArrayList<>();

    // Category assignments give priority. Only locks, frozen pages and allow lists forbid
    // placement.
    for (int rank = 3; rank >= 0; rank--) {
      for (int pass = 0; pass < 2; pass++) {
        for (int page : pages) {
          PageDraft.Entry rule = dir.get(page);
          if (rank(rule.groups(), type) == rank) {
            for (int i = 9; i < Rows.end(rule.rows()); i++) {
              int add = Math.min(wanted, room.room(page, i, pass == 0));
              if (add > 0) {
                result.add(new Intake.Change(page, i, add));
                wanted -= add;
                if (wanted == 0) {
                  return result;
                }
              }
            }
          }
        }
      }
    }

    return result;
  }

  record Change(int page, int slot, int amount) {}

  interface Room {
    int room(int var1, int var2, boolean var3);
  }
}
