package dev.pages;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

final class WearTotals {
  private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
  final Map<String, Double> sums = new HashMap<>();

  boolean first(Object stack) {
    return this.seen.add(stack);
  }

  void add(String id, double amount) {
    if (Double.isFinite(amount) && Math.abs(amount) <= 1024.0 && amount != 0.0) {
      this.sums.merge(id, amount, Double::sum);
    }
  }

  void reconcile(Set<String> previous, BiConsumer<String, Double> put) {
    for (String id : previous) {
      if (!this.sums.containsKey(id)) {
        put.accept(id, 0.0);
      }
    }

    this.sums.forEach(put);
  }
}
