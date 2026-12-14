package dev.pages;

import java.util.Arrays;
import java.util.List;

final class PageDraft {
    static final int ROWS = 8;
    static final Entry DEFAULT = new Entry("", 0, 1, Rows.MIN);

    record Entry(String name, int groups, int factor, int rows) {
        Entry(String name, int groups, int factor) {
            this(name, groups, factor, Rows.MIN);
        }

        boolean valid() {
            return this.name.length() <= 24
                && this.groups >= 0 && this.groups <= ItemClassifier.ALL_MASK
                && Limits.factor(this.factor) == this.factor
                && Rows.count(this.rows) == this.rows;
        }
    }

    static int bit(int type) {
        return ItemClassifier.bit(type);
    }

    static boolean matches(int mask, int type) {
        return ItemClassifier.matches(mask, type);
    }

    private final Entry[] pages = new Entry[Limits.MAX_PAGES];
    int size;
    int current;
    int first;

    PageDraft(List<Entry> source, int selected) {
        Arrays.fill(this.pages, DEFAULT);
        this.size = source.size();
        for (int i = 0; i < this.size; i++) {
            this.pages[i] = source.get(i);
        }
        select(selected);
    }

    Entry at(int i) {
        return this.pages[i];
    }

    void setAt(int i, Entry entry) {
        if (i >= 0 && i < this.size) {
            this.pages[i] = entry;
        }
    }

    Entry entry() {
        return this.pages[this.current];
    }

    void rename(String name) {
        this.pages[this.current] = new Entry(name, entry().groups(), entry().factor(), entry().rows());
    }

    void toggle(int type) {
        this.pages[this.current] = new Entry(entry().name(), entry().groups() ^ bit(type), entry().factor(), entry().rows());
    }

    void factor(int n) {
        this.pages[this.current] = new Entry(entry().name(), entry().groups(), n, entry().rows());
    }

    void rows(int n) {
        this.pages[this.current] = new Entry(entry().name(), entry().groups(), entry().factor(), Rows.count(n));
    }

    void scrollTo(int offset) {
        this.first = Math.max(0, Math.min(Math.max(0, this.size - ROWS), offset));
    }

    void select(int page) {
        this.current = Math.max(0, Math.min(this.size - 1, page));
        if (this.current < this.first) scrollTo(this.current);
        if (this.current >= this.first + ROWS) scrollTo(this.current - ROWS + 1);
    }

    void resize(int n) {
        if (n < 1 || n > Limits.MAX_PAGES || n == this.size) return;
        boolean grows = (n > this.size);
        this.size = n;
        scrollTo(grows ? (this.size - ROWS) : this.first);
        if (this.current >= this.size) select(this.size - 1);
    }

    List<Entry> snapshot() {
        return List.copyOf(Arrays.asList(this.pages).subList(0, this.size));
    }
}
