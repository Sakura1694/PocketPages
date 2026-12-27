package dev.pages;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

final class Packing<T> {
  final BiPredicate<T, T> same;
  final ToIntFunction<T> count;
  final ToIntFunction<T> limit;
  final ObjIntConsumer<T> set;
  final Function<T, T> copy;
  final Function<T, ?> kind;

  Packing(
      BiPredicate<T, T> same,
      ToIntFunction<T> count,
      ToIntFunction<T> limit,
      ObjIntConsumer<T> set,
      Function<T, T> copy) {
    this(same, count, limit, set, copy, s -> 0);
  }

  Packing(
      BiPredicate<T, T> same,
      ToIntFunction<T> count,
      ToIntFunction<T> limit,
      ObjIntConsumer<T> set,
      Function<T, T> copy,
      Function<T, ?> kind) {
    this.kind = kind;
    this.same = same;
    this.count = count;
    this.limit = limit;
    this.set = set;
    this.copy = copy;
  }

  void fill(T from, List<T> into, boolean empty) {
    for (int i = 0; i < into.size() && this.count.applyAsInt(from) > 0; i++) {
      T dest = into.get(i);
      if (empty == (dest == null) && (empty || this.same.test(from, dest))) {
        int before = empty ? 0 : this.count.applyAsInt(dest);
        int n =
            Math.min(
                this.count.applyAsInt(from), this.limit.applyAsInt(empty ? from : dest) - before);
        if (n > 0) {
          if (empty) {
            into.set(i, dest = this.copy.apply(from));
          }

          this.set.accept(dest, before + n);
          this.set.accept(from, this.count.applyAsInt(from) - n);
        }
      }
    }
  }

  List<T> batch(List<T> source, List<T> target, int preferred) {
    List<T> plan = new ArrayList<>(target.size());

    for (T cell : target) {
      plan.add(cell == null ? null : this.copy.apply(cell));
    }

    for (int i = 0; i < source.size(); i++) {
      T remaining = this.copy.apply(source.get(i));
      if (i == 0 && preferred >= 0 && preferred < plan.size()) {
        T at = plan.get(preferred);
        if (at == null || this.same.test(at, remaining)) {
          int before = at == null ? 0 : this.count.applyAsInt(at);
          int put =
              Math.min(this.count.applyAsInt(remaining), this.limit.applyAsInt(remaining) - before);
          if (put > 0) {
            T next = this.copy.apply(remaining);
            this.set.accept(next, before + put);
            plan.set(preferred, next);
            this.set.accept(remaining, this.count.applyAsInt(remaining) - put);
          }
        }
      }

      this.fill(remaining, plan, false);
      this.fill(remaining, plan, true);
      if (this.count.applyAsInt(remaining) > 0) {
        return null;
      }
    }

    return plan;
  }

  void transfer(List<T> from, List<T> into, boolean matching, boolean refill) {
    for (int i = 0; i < from.size(); i++) {
      T s = from.get(i);
      if (s != null
          && (!matching || into.stream().anyMatch(t -> t != null && this.same.test(s, (T) t)))) {
        this.fill(s, into, false);
        if (!refill) {
          this.fill(s, into, true);
        }

        if (this.count.applyAsInt(s) == 0) {
          from.set(i, null);
        }
      }
    }
  }

  List<T> sort(List<T> input, Comparator<T> order, int[] preferred, ToIntFunction<T> category) {
    return sort(input, order, preferred, category, null);
  }

  List<T> sort(List<T> input, Comparator<T> order, int[] preferred, ToIntFunction<T> category,
               BiPredicate<Integer, T> accepts) {
    List<T> packed = new ArrayList<>();
    Map<Object, List<T>> partial = new HashMap<>();

    for (T original : input) {
      if (original != null) {
        T s = this.copy.apply(original);
        int cap = this.limit.applyAsInt(s);
        if (cap > 1) {
          Object key = this.kind.apply(s);
          List<T> open = partial.get(key);
          if (open != null) {
            this.fill(s, open, false);
            open.removeIf(t -> this.count.applyAsInt((T) t) >= this.limit.applyAsInt(t));
          }

          int n = this.count.applyAsInt(s);
          if (n > 0 && n < cap) {
            partial.computeIfAbsent(key, k -> new ArrayList<>()).add(s);
          }
        }

        if (this.count.applyAsInt(s) > 0) {
          packed.add(s);
        }
      }
    }

    packed.sort(order);
    return place(packed, preferred, category, accepts);
  }

  private int first(BitSet candidates, int slot, List<T> items, BiPredicate<Integer,T> accepts) {
    int index = candidates.nextSetBit(0);
    while (index >= 0 && accepts != null && !accepts.test(slot, items.get(index)))
      index = candidates.nextSetBit(index + 1);
    return index;
  }

  // Only ordinary stacks reach the placement phase. Each stack takes exactly one slot.
  private List<T> place(List<T> packed, int[] preferred, ToIntFunction<T> category, BiPredicate<Integer,T> accepts) {
    if (packed.size() > preferred.length) return null;
    List<T> result = new ArrayList<>(Collections.nCopies(preferred.length, null));
    BitSet live = new BitSet();
    live.set(0, packed.size());
    Map<Integer, BitSet> groups = new HashMap<>();
    int[] ids = new int[packed.size()];
    for (int i = 0; i < packed.size(); i++) {
      T item = packed.get(i);
      if (count.applyAsInt(item) > limit.applyAsInt(item)) return null;
      ids[i] = category.applyAsInt(item);
      groups.computeIfAbsent(ids[i], k -> new BitSet()).set(i);
    }

    // Prefer exact categories, then related categories, unrestricted slots, and finally any
    // vacancy.
    for (int pass = 0; pass < 4 && !live.isEmpty(); pass++) {
      for (int i = 0; i < preferred.length && !live.isEmpty(); i++) {
        if (result.get(i) != null || pass == 2 && preferred[i] != 0) continue;
        int pick;
        if (pass < 2) {
          if (preferred[i] == 0) continue;
          pick = Integer.MAX_VALUE;
          for (Entry<Integer, BitSet> group : groups.entrySet()) {
            if (Categories.rank(preferred[i], group.getKey()) != 2 - pass) continue;
            int first = first(group.getValue(), i, packed, accepts);
            if (first >= 0) pick = Math.min(pick, first);
          }
          if (pick == Integer.MAX_VALUE) continue;
        } else {
          pick = first(live, i, packed, accepts);
          if (pick < 0) continue;
        }
        result.set(i, packed.get(pick));
        live.clear(pick);
        groups.get(ids[pick]).clear(pick);
      }
    }
    return live.isEmpty() ? result : null;
  }
}
