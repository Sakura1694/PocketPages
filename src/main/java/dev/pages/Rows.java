package dev.pages;

import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

final class Rows {
    static final int MIN = 3;
    static final int MAX = 18;
    static final int WIDTH = 9;

    static int count(int n) {
        return (n >= MIN && n <= MAX) ? n : MIN;
    }

    static int clamp(int first, int rows) {
        return Math.max(0, Math.min(count(rows) - MIN, first));
    }

    static int end(int rows) {
        return 9 + WIDTH * count(rows);
    }

    static int logical(int physical, int first) {
        return physical + first * WIDTH;
    }

    static int physical(int logical, int first) {
        int slot = logical - first * WIDTH;
        return (slot >= 9 && slot < 36) ? slot : -1;
    }

    static <T> void move(
        boolean samePage, int from, int to, T[] window,
        IntFunction<T> visible, IntFunction<T> load,
        BiConsumer<Integer, T> save, IntConsumer forget, BiConsumer<Integer, T> show
    ) {
        for (int i = 9; i < 36; i++) {
            int id = logical(i, to);
            int old = samePage ? physical(id, from) : -1;
            window[i - 9] = (old >= 0) ? visible.apply(old) : load.apply(id);
        }
        for (int i = 9; i < 36; i++) {
            int id = logical(i, from);
            if (!samePage || physical(id, to) < 0) {
                save.accept(id, visible.apply(i));
            }
        }
        for (int i = 9; i < 36; i++) {
            forget.accept(logical(i, to));
            show.accept(i, window[i - 9]);
        }
    }

    static int center(int logical, int rows) {
        return clamp((logical - 9) / WIDTH - 1, rows);
    }

    static String lockKey(int page, int slot) {
        int block = (slot - 9) / 27;
        return "locks" + page + ((block == 0) ? "" : ("_" + block));
    }

    static int bit(int slot) {
        return 1 << ((slot - 9) % 27);
    }

    static int thumb(int rows) {
        return Math.max(8, 162 / count(rows));
    }

    static int handle(int first, int rows) {
        return (rows <= MIN) ? 0 : Math.round(((54.0F - thumb(rows)) * clamp(first, rows)) / (rows - MIN));
    }

    static int fromHandle(double top, int rows) {
        if (rows <= MIN) return 0;
        return clamp((int) Math.round(top * (rows - MIN) / (54.0D - thumb(rows))), rows);
    }
}
