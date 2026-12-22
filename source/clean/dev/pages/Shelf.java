package dev.pages;

record Shelf(int x, int y, int unit, int columns, int first, int count) {
  static Shelf layout(int width, int height, int left, int first, int rows, boolean expanded) {
    int edge = Math.min(left - 19, (width - 195) / 2 - 19);
    return at(edge, height, first, rows, expanded);
  }

  private static Shelf at(int edge, int height, int first, int rows, boolean expanded) {
    int count = expanded ? rows : 3;
    int available = height - 80;
    int normal = Math.min((edge - 16) / 9, available / count);
    int narrow = Math.min((edge - 16) / 3, available / (count * 3));
    boolean wrap = normal < 9 && narrow > normal;
    int columns = wrap ? 3 : 9;
    int unit = Math.max(2, Math.min(18, wrap ? narrow : normal));
    int top = (height + 16 - unit * (9 / columns) * count) / 2;
    return new Shelf(edge - 12 - columns * unit, top, unit, columns, expanded ? 0 : first, count);
  }

  int width() {
    return this.columns * this.unit;
  }

  int height() {
    return this.count * 9 / this.columns * this.unit;
  }

  int trackX() {
    return this.x + this.width() + 5;
  }

  int trackY() {
    return this.y + (this.height() - 54) / 2;
  }

  int left(int id) {
    return this.x + (id - 9 - this.first * 9) % this.columns * this.unit;
  }

  int top(int id) {
    return this.y + (id - 9 - this.first * 9) / this.columns * this.unit;
  }

  boolean inside(double mx, double my) {
    return mx >= this.x - 4
        && mx < this.x + this.width() + 4
        && my >= this.y - 16
        && my < this.y + this.height() + 4;
  }

  int cell(double mx, double my) {
    return !(mx < this.x)
            && !(mx >= this.x + this.width())
            && !(my < this.y)
            && !(my >= this.y + this.height())
        ? 9
            + this.first * 9
            + (int) (my - this.y) / this.unit * this.columns
            + (int) (mx - this.x) / this.unit
        : -1;
  }
}
