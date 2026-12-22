package dev.pages;

import java.util.BitSet;
import java.util.Comparator;
import java.util.List;

record GridShape(int width, int rows, int[] order) {
  static boolean validStorage(int count, int rows) {
    return count >= 5 && count <= 512 && rows > 0 && count % rows == 0 && count / rows >= 3;
  }

  static GridShape detect(List<GridShape.Cell> cells, int backingSize) {
    if (cells.size() >= 5 && cells.size() <= 512 && backingSize == cells.size()) {
      List<GridShape.Cell> order =
          cells.stream()
              .sorted(
                  Comparator.comparingInt(GridShape.Cell::y).thenComparingInt(GridShape.Cell::x))
              .toList();
      GridShape.Cell first = order.get(0);
      int width = 1;

      while (width < order.size() && order.get(width).y == first.y) {
        width++;
      }

      if (width >= 3 && order.size() % width == 0 && first.x >= 0 && first.y >= 0) {
        int pitchX = order.get(1).x - first.x;
        int pitchY = width == order.size() ? 18 : order.get(width).y - first.y;
        if (pitchX >= 16 && pitchX <= 24 && pitchY >= 16 && pitchY <= 24) {
          BitSet keys = new BitSet();
          int[] ids = new int[order.size()];

          for (int i = 0; i < ids.length; i++) {
            GridShape.Cell c = order.get(i);
            if (c.x != first.x + i % width * pitchX
                || c.y != first.y + i / width * pitchY
                || c.backing < 0
                || c.backing >= backingSize
                || keys.get(c.backing)) {
              return null;
            }

            keys.set(c.backing);
            ids[i] = c.address;
          }

          return new GridShape(width, ids.length / width, ids);
        } else {
          return null;
        }
      } else {
        return null;
      }
    } else {
      return null;
    }
  }

  record Cell(int x, int y, int address, int backing) {}
}
