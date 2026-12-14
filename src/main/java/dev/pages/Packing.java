package dev.pages;

import java.util.*;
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

    Packing(BiPredicate<T, T> same, ToIntFunction<T> count, ToIntFunction<T> limit, ObjIntConsumer<T> set, Function<T, T> copy) {
        this.same = same;
        this.count = count;
        this.limit = limit;
        this.set = set;
        this.copy = copy;
    }

    void fill(T from, List<T> into, boolean empty, int multiplier) {
        for (int i = 0; i < into.size() && this.count.applyAsInt(from) > 0; i++) {
            T dest = into.get(i);
            if (empty == (dest == null) && (empty || this.same.test(from, dest))) {
                int before = empty ? 0 : this.count.applyAsInt(dest);
                int n = Math.min(
                    this.count.applyAsInt(from),
                    Limits.cap(this.limit.applyAsInt(empty ? from : dest), multiplier) - before
                );
                if (n > 0) {
                    if (empty) into.set(i, dest = this.copy.apply(from));
                    this.set.accept(dest, before + n);
                    this.set.accept(from, this.count.applyAsInt(from) - n);
                }
            }
        }
    }

    void transfer(List<T> from, List<T> into, boolean matching, boolean refill) {
        transfer(from, into, matching, refill, 1);
    }

    void transfer(List<T> from, List<T> into, boolean matching, boolean refill, int multiplier) {
        for (int i = 0; i < from.size(); i++) {
            T s = from.get(i);
            if (s != null && (!matching || into.stream().anyMatch(t -> t != null && this.same.test(s, t)))) {
                fill(s, into, false, multiplier);
                if (!refill) fill(s, into, true, multiplier);
                if (this.count.applyAsInt(s) == 0) from.set(i, null);
            }
        }
    }

    List<T> sort(List<T> input, Comparator<T> order, int[] preferred, int[] factors, ToIntFunction<T> category) {
        int maxFactor = 1;
        for (int f : factors) maxFactor = Math.max(maxFactor, Limits.factor(f));
        List<T> packed = new ArrayList<>();
        for (T original : input) {
            if (original != null) {
                T s = this.copy.apply(original);
                if (this.limit.applyAsInt(s) > 1) fill(s, packed, false, maxFactor);
                if (this.count.applyAsInt(s) > 0) packed.add(s);
            }
        }
        packed.sort(order);
        List<T> regular = place(packed, preferred, factors, category, false);
        if (regular != null) return regular;

        packed.sort(Comparator.<T>comparingDouble(s -> (double) this.count.applyAsInt(s) / this.limit.applyAsInt(s)).reversed());
        List<T> retry = place(packed, preferred, factors, category, true);
        if (retry == null) return null;

        Map<Long, List<Integer>> slots = new LinkedHashMap<>();
        for (int i = 0; i < retry.size(); i++) {
            long key = (((long) factors[i]) << 32) | (preferred[i] & 0xFFFFFFFFL);
            slots.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
        }
        for (List<Integer> positions : slots.values()) {
            List<T> values = new ArrayList<>();
            for (int k : positions) values.add(retry.get(k));
            values.sort(Comparator.nullsLast(order));
            for (int j = 0; j < positions.size(); j++) {
                retry.set(positions.get(j), values.get(j));
            }
        }
        return retry;
    }

    private List<T> place(List<T> source, int[] preferred, int[] factors, ToIntFunction<T> category, boolean largestFirst) {
        List<T> packed = new ArrayList<>(source);
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < preferred.length; i++) positions.add(i);
        if (largestFirst) positions.sort(Comparator.<Integer>comparingInt(i -> factors[i]).reversed());

        List<T> result = new ArrayList<>(Collections.nCopies(preferred.length, null));
        for (int pass = largestFirst ? 1 : 0; pass < 2; pass++) {
            for (int k : positions) {
                if (packed.isEmpty()) break;
                if (result.get(k) != null || (pass == 0 && preferred[k] == 0)) continue;

                int j = 0;
                if (pass == 0) {
                    while (j < packed.size() && !PageDraft.matches(preferred[k], category.applyAsInt(packed.get(j)))) j++;
                    if (j == packed.size()) continue;
                }
                if (largestFirst && preferred[k] != 0) {
                    T head = packed.get(0);
                    int need = (this.count.applyAsInt(head) + this.limit.applyAsInt(head) - 1) / this.limit.applyAsInt(head);
                    for (int m = 0; m < packed.size(); m++) {
                        T candidate = packed.get(m);
                        int units = (this.count.applyAsInt(candidate) + this.limit.applyAsInt(candidate) - 1) / this.limit.applyAsInt(candidate);
                        if (units >= Math.min(need, factors[k]) && PageDraft.matches(preferred[k], category.applyAsInt(candidate))) {
                            j = m;
                            break;
                        }
                    }
                }
                T item = packed.get(j);
                int cap = Limits.cap(this.limit.applyAsInt(item), factors[k]);
                int total = this.count.applyAsInt(item);
                if (total <= cap) {
                    result.set(k, packed.remove(j));
                } else {
                    T split = this.copy.apply(item);
                    this.set.accept(split, cap);
                    T remaining = this.copy.apply(item);
                    this.set.accept(remaining, total - cap);
                    packed.set(j, remaining);
                    result.set(k, split);
                }
            }
        }
        return packed.isEmpty() ? result : null;
    }
}
