package dev.pages;

import java.util.List;
import java.util.TreeSet;

final class PageDraft {
  static final int ROWS = 8;
  static final int ALL = (1 << Categories.LIMIT) - 1;
  static final PageDraft.Entry DEFAULT = new PageDraft.Entry("", 0, 3);
  private Directory pages;
  int size;
  int current;
  int first;
  boolean all;
  final TreeSet<Integer> exceptions = new TreeSet<>();

  static int bit(int type) {
    return type >= 1 && type <= Categories.LIMIT ? 1 << type - 1 : 0;
  }

  static boolean matches(int mask, int type) {
    return (mask & bit(type)) != 0;
  }

  PageDraft(List<PageDraft.Entry> source, int selected) {
    this.pages = new Directory(source);
    this.size = source.size();
    this.select(selected);
  }

  PageDraft.Entry at(int i) {
    return this.pages.get(i);
  }

  PageDraft.Entry entry() {
    return this.at(this.current);
  }

  void put(PageDraft.Entry v) {
    this.pages.assign(this.current, this.current + 1, v);
  }

  void rename(String name) {
    this.put(new PageDraft.Entry(name, this.entry().groups, this.entry().rows));
  }

  void toggle(int type) {
    this.put(
        new PageDraft.Entry(this.entry().name, this.entry().groups ^ bit(type), this.entry().rows));
  }

  void retainGroups(int allowed) {
    pages.runs.replaceAll(
        (start, entry) -> new Entry(entry.name, entry.groups & allowed, entry.rows));
  }

  void rows(int n) {
    this.put(new PageDraft.Entry(this.entry().name, this.entry().groups, Rows.count(n)));
  }

  void scrollTo(int offset) {
    this.first = Math.max(0, Math.min(this.size - 8, offset));
  }

  void select(int page) {
    this.current = Math.max(0, Math.min(this.size - 1, page));
    if (this.current < this.first) {
      this.scrollTo(this.current);
    }

    if (this.current - this.first >= 8) {
      this.scrollTo(this.current - 8 + 1);
    }
  }

  void resize(int n) {
    if (n >= 1 && n != this.size) {
      boolean grows = n > this.size;
      if (n > this.pages.size()) {
        this.pages = this.pages.slice(n);
      }

      this.size = n;
      this.exceptions.tailSet(n).clear();
      this.scrollTo(grows ? this.size - 8 : this.first);
      if (this.current >= this.size) {
        this.select(this.size - 1);
      }
    }
  }

  boolean checked(int n) {
    return this.all != this.exceptions.contains(n);
  }

  int selected() {
    return this.all ? this.size - this.exceptions.size() : this.exceptions.size();
  }

  void check(int n, boolean on) {
    if (on == this.all) {
      this.exceptions.remove(n);
    } else {
      this.exceptions.add(n);
    }
  }

  void sync(boolean groups, boolean rows) {
    PageDraft.Entry src = this.entry();
    TreeSet<Integer> cuts = new TreeSet<>(this.pages.runs.headMap(this.size).keySet());

    for (int n : this.exceptions) {
      cuts.add(n);
      cuts.add(n + 1);
    }

    cuts.add(this.size);
    int start = 0;

    for (int end : cuts) {
      if (start < end && this.checked(start)) {
        PageDraft.Entry old = this.at(start);
        this.pages.assign(
            start,
            end,
            new PageDraft.Entry(
                old.name, groups ? src.groups : old.groups, rows ? src.rows : old.rows));
      }

      start = end;
    }
  }

  Directory snapshot() {
    return this.pages.slice(this.size);
  }

  record Entry(String name, int groups, int rows) {

    boolean valid() {
      return this.name.length() <= 24
          && this.groups >= 0
          && this.groups <= ALL
          && Rows.count(this.rows) == this.rows;
    }
  }
}
