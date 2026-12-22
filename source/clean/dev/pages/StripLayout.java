package dev.pages;

import java.util.*;

/** One layout drives both hit testing and drawing. Coordinates are scaled GUI pixels. */
record StripLayout(int x, int y, int width, int height, List<Cell> cells) {
  static final int MULTI = 3, BUFF = 7, MORE = 8, TAKE = 23;
  static final List<Integer> DEFAULT = List.of(MULTI, 4, 5, 6, BUFF, TAKE);
  static final String[] NAMES = {
    "上一页", "页码", "下一页", "多选", "搜索", "智能整理", "编辑", "Buff", "更多", "整理全部", "撤回", "锁页", "锁格", "人物属性",
    "排序设置", "物品分类", "拾取设置", "页面管理", "整理本页", "整理容器", "存同类", "补满已有", "全存", "全取"
  };
  static final int[] SIZES = {0, 14, 16, 18, 20, 22, 24};
  static final List<Integer> AVAILABLE =
      java.util.stream.IntStream.range(3, NAMES.length).filter(i -> i != MORE).boxed().toList();

  static List<Integer> clean(List<? extends Integer> raw) {
    Set<Integer> result = new LinkedHashSet<>();
    for (int i : raw) if (AVAILABLE.contains(i)) result.add(i);
    return List.copyOf(result);
  }

  static List<Integer> actions(List<Integer> options, boolean box) {
    var ids = new ArrayList<>(List.of(0, 1, 2));
    for (int i : options) if (i < 19 || box) ids.add(i);
    ids.add(MORE);
    return ids;
  }

  record Cell(int id, int left, int top, int width, int height) {}

  int hit(double x, double y) {
    for (Cell c : cells)
      if (x >= c.left && x < c.left + c.width && y >= c.top && y < c.top + c.height) return c.id;
    return -1;
  }

  static int preferred(int size, int menuWidth, int count, boolean batch) {
    if (size > 0) return Math.max(14, Math.min(24, size));
    if (batch) return 18;
    return Math.min(20, Math.max(14, ((menuWidth - 4 - 28) / count) / 2 * 2));
  }

  private static int padding(int id) {
    return switch (id) {
      case 1 -> 28;
      case 20 -> 16;
      case 21, 22, TAKE -> 10;
      default -> 0;
    };
  }

  static StripLayout fit(
      List<Integer> ids,
      boolean batch,
      int size,
      int screenW,
      int screenH,
      int left,
      int top,
      int width,
      int height,
      boolean creative,
      int side) {
    int gap = creative ? 31 : 2;
    int room =
        switch (side) {
          case 0 -> screenH - (top + height + gap);
          case 1 -> top - gap;
          default -> screenH - 2;
        };
    int available =
        switch (side) {
          case 2 -> left - 3;
          case 3 -> screenW - left - width - 3;
          default -> screenW - 4;
        };
    int base = preferred(size, width, ids.size(), batch);
    int extra = 0;
    if (!batch) for (int id : ids) extra += padding(id);
    // Prefer a single row. Wrap large tool sets and use a side column in short windows.
    for (int rows = 1; rows <= ids.size(); rows++) {
      for (int h = base; h >= 14; h--) {
        if (h * rows > room) continue;
        int w = batch ? h + 6 : h;
        int wide = extra;
        if (available < w + wide) continue;
        int columns = Math.min(ids.size(), (available - wide) / w);
        if (side >= 2)
          columns =
              Math.min(columns, Math.max(batch ? 1 : 3, (ids.size() + room / h - 1) / (room / h)));
        if (columns <= 0 || columns * rows < ids.size() || !batch && columns < 3) continue;
        int used = (ids.size() + columns - 1) / columns;
        int totalWidth = w * columns + wide, totalHeight = h * used;
        int x =
            switch (side) {
              case 2 -> left - totalWidth - 2;
              case 3 -> left + width + 2;
              default ->
                  Math.max(1, Math.min(screenW - totalWidth - 1, left + (width - totalWidth) / 2));
            };
        int y =
            switch (side) {
              case 0 -> top + height + gap;
              case 1 -> top - gap - totalHeight;
              default ->
                  Math.max(
                      1, Math.min(screenH - totalHeight - 1, top + (height - totalHeight) / 2));
            };
        if (x < 0 || y < 0 || x + totalWidth > screenW || y + totalHeight > screenH) continue;
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
          int row = i / columns, j = i % columns, n = Math.min(columns, ids.size() - row * columns);
          int delta = 0, prefix = 0;
          if (!batch)
            for (int k = 0; k < n; k++) {
              int more = padding(ids.get(row * columns + k));
              delta += more;
              if (k < j) prefix += more;
            }
          int start = (totalWidth - w * n - delta) / 2;
          cells.add(
              new Cell(
                  ids.get(i),
                  start + j * w + prefix,
                  row * h,
                  w + (batch ? 0 : padding(ids.get(i))),
                  h));
        }
        return new StripLayout(x, y, totalWidth, totalHeight, cells);
      }
    }
    if (!batch && side >= 2) {
      // Very short windows: place the counter above the two arrows.
      for (int h = base; h >= 14; h--) {
        int widthNeeded = Math.max(40, 2 * h), heightNeeded = h * (2 + (ids.size() - 2) / 2);
        if (widthNeeded > available || heightNeeded > room) continue;
        int x = side == 2 ? left - widthNeeded - 2 : left + width + 2,
            y = (screenH - heightNeeded) / 2;
        List<Cell> cells = new ArrayList<>();
        cells.add(new Cell(1, 0, 0, widthNeeded, h));
        cells.add(new Cell(0, 0, h, widthNeeded / 2, h));
        cells.add(new Cell(2, widthNeeded / 2, h, widthNeeded / 2, h));
        for (int j = 3; j < ids.size(); j++)
          cells.add(
              new Cell(
                  ids.get(j),
                  (j - 3) % 2 * widthNeeded / 2,
                  (2 + (j - 3) / 2) * h,
                  widthNeeded / 2,
                  h));
        return new StripLayout(x, y, widthNeeded, heightNeeded, cells);
      }
    }
    return null;
  }
}
