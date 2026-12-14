package dev.pages;

import java.util.List;
import java.util.Locale;

final class Choices {
    static final int ROWS = 8;

    record Entry(String id, String name) {}

    final List<Entry> entries;
    List<Entry> matches;
    Entry selected;
    int first;

    Choices(List<Entry> entries) {
        this.entries = List.copyOf(entries);
        this.matches = this.entries;
    }

    void filter(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        this.matches = q.isEmpty()
            ? this.entries
            : this.entries.stream()
                .filter(e -> e.id().toLowerCase(Locale.ROOT).contains(q)
                          || e.name().toLowerCase(Locale.ROOT).contains(q))
                .toList();
        this.first = 0;
        if (this.selected != null && !this.matches.contains(this.selected)) {
            this.selected = null;
        }
    }

    int maxOffset() {
        return Math.max(0, this.matches.size() - ROWS);
    }

    void scrollTo(int n) {
        this.first = Math.max(0, Math.min(maxOffset(), n));
    }

    Entry row(int n) {
        return (n >= 0 && n < ROWS && this.first + n < this.matches.size())
            ? this.matches.get(this.first + n)
            : null;
    }
}
