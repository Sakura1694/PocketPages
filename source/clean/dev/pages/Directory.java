package dev.pages;

import java.util.AbstractList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;

final class Directory extends AbstractList<PageDraft.Entry> {
  final int length;
  final TreeMap<Integer, PageDraft.Entry> runs = new TreeMap<>();

  Directory(int size) {
    this.length = size;
    if (size > 0) {
      this.runs.put(0, PageDraft.DEFAULT);
    }
  }

  Directory(List<PageDraft.Entry> src) {
    this(src.size());
    if (src instanceof Directory d) {
      this.runs.putAll(d.runs);
    } else {
      for (int i = 0; i < this.length; i++) {
        if (i == 0 || !src.get(i).equals(src.get(i - 1))) {
          this.runs.put(i, src.get(i));
        }
      }
    }
  }

  @Override
  public int size() {
    return this.length;
  }

  public PageDraft.Entry get(int n) {
    Objects.checkIndex(n, this.length);
    return this.runs.floorEntry(n).getValue();
  }

  int end(int n) {
    Integer next = this.runs.higherKey(n);
    return next == null ? this.length : next;
  }

  Directory slice(int n) {
    Directory d = new Directory(n);
    d.runs.putAll(this.runs.headMap(n));
    if (this.length < n) {
      d.runs.put(this.length, PageDraft.DEFAULT);
    }

    return d;
  }

  void assign(int start, int end, PageDraft.Entry v) {
    if (start < end) {
      if (end < this.length) {
        this.runs.put(end, this.get(end));
      }

      this.runs.subMap(start, true, end, false).clear();
      if (start == 0 || !this.get(start - 1).equals(v)) {
        this.runs.put(start, v);
      }

      if (v.equals(this.runs.get(end))) {
        this.runs.remove(end);
      }
    }
  }
}
