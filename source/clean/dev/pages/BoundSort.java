package dev.pages;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Reserve capacity before category sorting, using only the unlocked cells in the plan. */
final class BoundSort {
  static List<ItemStack> sort(
      CompoundTag d,
      List<Integer> pages,
      List<ItemStack> stacks,
      int[] rules,
      Comparator<ItemStack> order,
      CategoryRules categories, boolean filtered) {
    Map<Integer, List<Integer>> cells = new HashMap<>();
    Map<Integer, List<ItemStack>> reserved = new HashMap<>();
    List<ItemStack> free = new ArrayList<>(stacks);
    int[] targets = new int[stacks.size()];
    for (int i = 0; i < stacks.size(); i++) {
      int page = pages.get(i);
      cells.computeIfAbsent(page, k -> new ArrayList<>()).add(i);
      ItemStack s = stacks.get(i);
      targets[i] = s == null ? -1 : PageBindings.target(d, s);
    }
    // Residents go first, so another variant cannot push them out of their own page.
    for (int pass = 0; pass < 2; pass++)
      for (int i = 0; i < stacks.size(); i++) {
        int dest = targets[i];
        if (dest < 0 || (pages.get(i) == dest) != (pass == 0) || !cells.containsKey(dest)) continue;
        ItemStack s = stacks.get(i);
        if (pass == 1 && !PageFilter.allows(d, dest, s)) continue;
        var bucket = reserved.computeIfAbsent(dest, k -> new ArrayList<>());
        ItemStack remaining = s.m_41777_();
        if (Storage.base(s) > 1) Organize.pack.fill(remaining, bucket, false);
        if (!remaining.m_41619_() && bucket.size() < cells.get(dest).size()) {
          bucket.add(remaining);
          free.set(i, null);
        } else free.set(i, remaining.m_41619_() ? null : remaining);
      }
    var result = new ArrayList<ItemStack>(Collections.nCopies(stacks.size(), null));
    for (var e : reserved.entrySet()) {
      var dest = cells.get(e.getKey());
      var items = e.getValue();
      items.sort(order);
      for (int i = 0; i < items.size(); i++) result.set(dest.get(i), items.get(i));
    }
    // Give limited pages first choice within each priority tier. Map back to their
    // original slots before applying the independent page orders and layouts.
    int[] open = new int[stacks.size()];
    int[] indices = new int[open.length];
    int size = 0;
    for (int pass = filtered ? 0 : 1; pass < 2; pass++) {
      for (int i = 0; i < result.size(); i++) {
        if (result.get(i) != null) continue;
        if (filtered && PageFilter.hasFilter(d, pages.get(i)) != (pass == 0)) continue;
        indices[size] = i;
        open[size++] = rules[i];
      }
    }
    var rest = Organize.pack.sort(
        free, order, Arrays.copyOf(open, size), s -> Classifier.type(s, categories),
        filtered ? (slot, item) -> PageFilter.allows(d, pages.get(indices[slot]), item) : null);
    if (rest == null) return null;
    for (int i = 0; i < size; i++) result.set(indices[i], rest.get(i));
    return result;
  }
}
