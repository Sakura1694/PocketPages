package dev.pages;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import java.util.function.BiPredicate;

final class UndoHistory<P, M, S> {
  private final WeakHashMap<P, UndoHistory.Change<M, S>> records = new WeakHashMap<>();
  private final BiPredicate<S, S> same;

  UndoHistory(BiPredicate<S, S> same) {
    this.same = same;
  }

  boolean has(P p) {
    return this.records.containsKey(p);
  }

  void clear(P p) {
    this.records.remove(p);
  }

  void record(P p, M menu, S before, S after) {
    if (!this.same.test(before, after)) {
      this.records.put(p, new UndoHistory.Change<>(new WeakReference<>(menu), before, after));
    }
  }

  S take(P p, M menu, S current) {
    UndoHistory.Change<M, S> change = this.records.get(p);
    if (change != null && change.menu.get() == menu && this.same.test(change.after, current)) {
      this.clear(p);
      return change.before;
    } else {
      return null;
    }
  }

  private record Change<M, S>(WeakReference<M> menu, S before, S after) {}
}
