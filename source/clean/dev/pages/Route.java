package dev.pages;

import java.util.Map.Entry;
import java.util.function.IntPredicate;

final class Route {
  static boolean move(Directory pages, int source, int type, IntPredicate insert) {
    int own = pages.get(source).groups();
    int rank = Categories.rank(own, type);
    if (rank == 2) {
      return false;
    } else {
      for (int goal = 2; goal >= 0 && (goal > rank || goal == 0 && rank == 0 && own != 0); goal--) {
        for (Entry<Integer, PageDraft.Entry> e : pages.runs.entrySet()) {
          int mask = e.getValue().groups();
          if (goal == 0 ? mask == 0 : Categories.rank(mask, type) == goal) {
            int end = pages.end(e.getKey());

            for (int i = e.getKey(); i < end; i++) {
              if (i != source && insert.test(i)) {
                return true;
              }
            }
          }
        }
      }

      return false;
    }
  }
}
