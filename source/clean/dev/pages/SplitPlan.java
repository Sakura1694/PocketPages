package dev.pages;

import java.util.LinkedHashMap;
import java.util.Map;

/** One calculation for the visual preview and server placement. */
final class SplitPlan {
  private final Map<Integer, Integer> original = new LinkedHashMap<>();
  private final int total;
  private final int limit;

  SplitPlan(int total, int limit) {
    this.total = total;
    this.limit = limit;
  }

  void add(int cell, int current) {
    if (current >= 0 && current < limit && original.size() < total)
      original.putIfAbsent(cell, current);
  }

  int[] cells() {
    return original.keySet().stream().mapToInt(Integer::intValue).toArray();
  }

  boolean preview() {
    return original.size() > 1;
  }

  boolean contains(int id) {
    return original.containsKey(id);
  }

  int count(int cell) {
    return Math.min(limit, original.get(cell) + total / original.size());
  }

  boolean capped(int cell) {
    return original.get(cell) + total / original.size() > limit;
  }

  int remainder() {
    int left = total;
    for (var entry : original.entrySet()) left -= count(entry.getKey()) - entry.getValue();
    return left;
  }
}
