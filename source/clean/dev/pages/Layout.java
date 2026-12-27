package dev.pages;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map.Entry;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class Layout {
  private static final Pattern KEY =
      Pattern.compile(
          "(name|group|groups|rows|first|frozen|mode|locks|allow|p)([0-9]+)(?:_[0-9]+)?");

  private static int pageNumber(Matcher m) {
    try {
      return Integer.parseInt(m.group(2));
    } catch (NumberFormatException malformed) {
      return -1; // Keep unrecognised legacy keys untouched.
    }
  }

  static SortedSet<Integer> used(CompoundTag d) {
    TreeSet<Integer> result = new TreeSet<>();
    result.add(d.m_128451_("active"));

    for (String key : d.m_128431_()) {
      Matcher m = KEY.matcher(key);
      if (m.matches()) {
        int page = pageNumber(m);
        if (page >= 0) result.add(page);
      }
    }

    return result;
  }

  static CompoundTag range(CompoundTag d, int page) {
    ListTag list = d.m_128437_("layout", 10);
    int lo = 0;
    int hi = list.size();

    while (lo + 1 < hi) {
      int mid = lo + hi >>> 1;
      if (list.m_128728_(mid).m_128451_("start") <= page) {
        lo = mid;
      } else {
        hi = mid;
      }
    }

    return list.m_128728_(lo);
  }

  static Directory directory(CompoundTag d) {
    Directory pages = new Directory(Storage.size(d));
    if (d.m_128441_("layout")) {
      for (Tag raw : d.m_128437_("layout", 10)) {
        CompoundTag v = (CompoundTag) raw;
        int start = v.m_128451_("start");
        if (start < 0 || start >= pages.size()) continue;
        pages.runs.put(
            start,
            new PageDraft.Entry(
                v.m_128461_("name"),
                d.m_128441_(CategoryRules.KEY)
                    ? v.m_128451_("groups")
                    : Categories.previous(v.m_128451_("groups")),
                v.m_128451_("rows")));
      }
    } else {
      for (int i : used(d)) {
        if (i >= 0 && i < pages.size()) {
          pages.assign(
              i,
              i + 1,
              new PageDraft.Entry(
                  d.m_128461_("name" + i), Organize.priorities(d, i), Storage.rows(d, i)));
        }
      }
    }

    return pages;
  }

  static void store(CompoundTag d, Directory pages) {
    ListTag list = new ListTag();
    boolean routing = false;

    for (Entry<Integer, PageDraft.Entry> change : pages.runs.entrySet()) {
      PageDraft.Entry entry = change.getValue();
      CompoundTag v = new CompoundTag();
      v.m_128405_("start", change.getKey());
      v.m_128359_("name", entry.name().strip().replaceAll("[\\p{Cntrl}§]", ""));
      v.m_128405_("groups", entry.groups());
      v.m_128405_("rows", entry.rows());
      list.add(v);
      routing |= entry.groups() != 0;
    }

    for (String key : new HashSet<>(d.m_128431_())) {
      Matcher m = KEY.matcher(key);
      if (m.matches()) {
        int n = pageNumber(m);
        if (n < 0) continue;
        if (n >= pages.size() || Set.of("name", "groups", "group", "rows").contains(m.group(1))) {
          d.m_128473_(key);
        }
      }
    }

    d.m_128365_("layout", list);
    d.m_128405_("pages", pages.size());
    d.m_128379_("routing", routing);
    PageBindings.trim(d);

    for (int n : used(d)) {
      int rows = pages.get(n).rows();
      if (d.m_128441_("first" + n)) {
        d.m_128405_("first" + n, Rows.clamp(d.m_128451_("first" + n), rows));
      }

      Organize.trimLocks(d, n, rows);
    }
  }

  static SortedSet<Integer> candidates(CompoundTag d, boolean all) {
    SortedSet<Integer> used = used(d);
    int size = Storage.size(d);
    used.removeIf(n -> n < 0 || n >= size);
    if (!all) {
      return used;
    } else {
      Directory pages = directory(d);
      long slots = 27L;

      for (int n : used) {
        slots += d.m_128469_("p" + n).m_128440_();
      }

      HashMap<Integer, Long> missing = new HashMap<>();
      TreeSet<Integer> result = new TreeSet<>(used);
      for (String id : d.m_128469_(PageBindings.KEY).m_128431_()) {
        int target = PageBindings.target(d, id);
        if (target >= 0) result.add(target);
      }

      for (int start : pages.runs.keySet()) {
        int end = pages.end(start);
        PageDraft.Entry entry = pages.get(start);
        int key = entry.groups();
        long need = missing.getOrDefault(key, slots);

        for (int n = start; n < end && need > 0L; n++) {
          if (!used.contains(n)) {
            result.add(n);
            need -= entry.rows() * 9;
          }
        }

        missing.put(key, need);
      }

      return result;
    }
  }
}
