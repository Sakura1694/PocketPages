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
    return x >= -1.0 && x < 17.0 && y >= -1.0 && y < 17.0;
  }

  void clear() {
    this.remainder = 0.0;
    this.target = this.sent = -1;
  }

  void wheel(double delta, long now, int shown, int size) {
    this.wheel(delta, now, shown, size, true);
  }

  void choose(int n, long now) {
    this.target = n;
    this.last = now;
    this.remainder = 0.0;
  }

  void wheel(double delta, long now, int shown, int size, boolean wrap) {
    if (Double.isFinite(delta) && delta != 0.0 && size >= 2) {
      if (now - this.last > 180L || delta * this.remainder < 0.0) {
        this.remainder = 0.0;
      }

      this.last = now;
      this.remainder += delta;
      int ticks = (int) (this.remainder + Math.copySign(1.0E-7, this.remainder));
      if (ticks != 0) {
        this.remainder -= ticks;
        long wanted = (long) (this.target < 0 ? shown : this.target) - ticks;
        this.target =
            wrap
                ? Math.floorMod(wanted, size)
                : (int) Math.max(0L, Math.min((long) (size - 1), wanted));
      }
    }
  }

  int flush(int shown, long now) {
    if (this.target < 0) {
      return -1;
    } else if (now - this.last > 3000L) {
      this.clear();
      return -1;
    } else {
      if (this.sent == shown) {
        this.sent = -1;
      }

      if (this.sent >= 0) {
        return -1;
      } else if (this.target == shown) {
        this.target = -1;
        return -1;
      } else {
        return this.sent = this.target;
      }
    }
  }

  boolean waiting(int shown) {
    return this.target >= 0 && this.target != shown || this.sent >= 0 && this.sent != shown;
  }
}
