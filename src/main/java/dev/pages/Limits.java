package dev.pages;

import java.util.function.IntPredicate;

final class Limits {
    static final int MAX_PAGES = 32;

    static int pages(int saved) {
        return (saved >= 1 && saved <= MAX_PAGES) ? saved : 5;
    }

    static int factor(int n) {
        return (n == 2 || n == 4 || n == 8) ? n : 1;
    }

    static int cap(int base, int multiplier) {
        return (base <= 1) ? 1 : (Math.min(64, base) * factor(multiplier));
    }

    static int blocked(int oldSize, int newSize, IntPredicate occupied) {
        for (int page = newSize; page < oldSize; page++) {
            if (occupied.test(page)) return page;
        }
        return -1;
    }
}
