package dev.pages;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

final class Choices {
  static final int ROWS = 8;
  final List<Choices.Entry> entries;
  List<Choices.Entry> matches;
  Choices.Entry selected;
  int first;

  Choices(List<Choices.Entry> entries) {
    this.entries = List.copyOf(entries);
    this.matches = this.entries;
  }

  private Comparator<Entry> priority = (a, b) -> 0;

  void prioritize(Comparator<Entry> order) {
    priority = order;
  }

  void filter(String query) {
    this.filter(query, e -> true);
  }

  void filter(String query, Predicate<Choices.Entry> allow) {
    String q = query.strip().toLowerCase(Locale.ROOT);
    this.matches =
        this.entries.stream()
            .filter(allow)
            .filter(e -> Pinyin.matches(e.name, e.id, q))
            .sorted(priority)
            .toList();
    this.first = 0;
    if (this.selected != null && !this.matches.contains(this.selected)) {
      this.selected = null;
    }
  }

  // Saving changes badges, but must not reorder the list under the cursor.
  void retainVisible(Predicate<Entry> allow) {
    matches = matches.stream().filter(allow).toList();
    if (selected != null && !matches.contains(selected)) selected = null;
    scrollTo(first);
  }

  void restoreSelection(String key, int previousFirst) {
    if (this.matches.isEmpty()) {
      this.selected = null;
      this.first = 0;
    } else {
      int index = 0;

      for (int i = 0; i < this.matches.size(); i++) {
        if (this.matches.get(i).id().equals(key)) {
          index = i;
          break;
        }
      }

      this.selected = this.matches.get(index);
      this.scrollTo(index >= previousFirst && index < previousFirst + 8 ? previousFirst : index);
    }
  }

  int maxOffset() {
    return Math.max(0, this.matches.size() - 8);
  }

  void scrollTo(int n) {
    this.first = Math.max(0, Math.min(this.maxOffset(), n));
  }

  Choices.Entry row(int n) {
    return n >= 0 && n < 8 && this.first + n < this.matches.size()
        ? this.matches.get(this.first + n)
        : null;
  }

  record Entry(String id, String name) {}
}
