package dev.pages;

final class PageInput {
    private double remainder;
    private long last;
    int target = -1;
    int sent = -1;

    static int advance(int current, int step, int size) {
        return Math.floorMod(current + Integer.signum(step), size);
    }

    static boolean inside(double x, double y) {
        return x >= -1.0D && x < 17.0D && y >= -1.0D && y < 17.0D;
    }

    void clear() {
        this.remainder = 0.0D;
        this.target = -1;
        this.sent = -1;
    }

    void wheel(double delta, long now, int shown, int size) {
        wheel(delta, now, shown, size, true);
    }

    void choose(int n, long now) {
        this.target = n;
        this.last = now;
        this.remainder = 0.0D;
    }

    void wheel(double delta, long now, int shown, int size, boolean wrap) {
        if (!Double.isFinite(delta) || delta == 0.0D || size < 2) return;
        if (now - this.last > 180L || delta * this.remainder < 0.0D) this.remainder = 0.0D;
        this.last = now;
        this.remainder += delta;
        int ticks = (int) (this.remainder + Math.copySign(1.0E-7D, this.remainder));
        if (ticks == 0) return;
        this.remainder -= ticks;
        long wanted = ((this.target < 0) ? shown : this.target) - ticks;
        this.target = wrap ? Math.floorMod(wanted, size) : (int) Math.max(0L, Math.min(size - 1L, wanted));
    }

    int flush(int shown, long now) {
        if (this.target < 0) return -1;
        if (now - this.last > 3000L) {
            clear();
            return -1;
        }
        if (this.sent == shown) this.sent = -1;
        if (this.sent >= 0) return -1;
        if (this.target == shown) {
            this.target = -1;
            return -1;
        }
        return this.sent = this.target;
    }

    boolean waiting(int shown) {
        return (this.target >= 0 && this.target != shown) || (this.sent >= 0 && this.sent != shown);
    }
}
