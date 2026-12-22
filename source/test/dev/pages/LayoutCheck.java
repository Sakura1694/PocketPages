package dev.pages;

import static dev.pages.Regression.check;

import java.util.*;

final class LayoutCheck {
  static void run() {
    check(StripLayout.AVAILABLE.size() == 20);
    check(StripLayout.clean(List.of(3, 3, -1, 21, 12, 99, 8)).equals(List.of(3, 21, 12)));
    check(StripLayout.actions(List.of(7, 22, 12), false).equals(List.of(0, 1, 2, 7, 12, 8)));
    check(StripLayout.actions(List.of(), true).equals(List.of(0, 1, 2, 8)));
    var chest = StripLayout.actions(StripLayout.DEFAULT, true);
    check(
        chest.contains(StripLayout.TAKE)
            && !StripLayout.actions(StripLayout.DEFAULT, false).contains(StripLayout.TAKE));
    check(!StripLayout.actions(List.of(3, 4), true).contains(StripLayout.TAKE));
    var custom = StripLayout.actions(List.of(StripLayout.TAKE, 3, 6), true);
    check(custom.indexOf(StripLayout.TAKE) == 3);
    var screenshot = StripLayout.fit(chest, false, 0, 640, 360, 232, 69, 176, 222, false, 0);
    var take =
        screenshot.cells().stream()
            .filter(c -> c.id() == StripLayout.TAKE)
            .findFirst()
            .orElseThrow();
    check(
        take.width() >= 24 && screenshot.hit(take.left() + 1, take.top() + 1) == StripLayout.TAKE);
    System.out.println(
        "PASS Take All default in chests, hidden in bag, removable, reorderable, label bounds");
    int checks = 0;
    for (int h : new int[] {240, 270, 320, 480, 720})
      for (int w : new int[] {320, 427, 640, 960})
        for (int menuH : new int[] {166, 194, 222})
          for (int menuW : new int[] {176, 195, 218})
            for (boolean tabs : new boolean[] {true, false})
              for (int size : StripLayout.SIZES)
                for (int type = 0; type < 4; type++) {
                  int left = (w - menuW) / 2, top = (h - menuH) / 2;
                  var ids =
                      type == 3
                          ? java.util.stream.IntStream.range(0, 11).boxed().toList()
                          : StripLayout.actions(
                              type == 0
                                  ? StripLayout.DEFAULT
                                  : type == 1 ? List.of() : StripLayout.AVAILABLE,
                              true);
                  boolean any = false;
                  for (int side = 0; side < 4; side++) {
                    var a =
                        StripLayout.fit(
                            ids, type == 3, size, w, h, left, top, menuW, menuH, tabs, side);
                    if (a == null) continue;
                    any = true;
                    checks++;
                    check(
                        a.x() >= 0
                            && a.y() >= 0
                            && a.x() + a.width() <= w
                            && a.y() + a.height() <= h);
                    int gap = tabs ? 29 : 0;
                    check(
                        a.x() + a.width() <= left
                            || a.x() >= left + menuW
                            || a.y() + a.height() <= top - gap
                            || a.y() >= top + menuH + gap);
                    check(
                        a.cells().size() == ids.size()
                            && a.hit(-1, 0) == -1
                            && a.hit(0, -1) == -1
                            && a.hit(a.width(), 0) == -1
                            && a.hit(0, a.height()) == -1);
                    for (var cell : a.cells()) {
                      check(a.hit(cell.left(), cell.top()) == cell.id());
                      check(
                          a.hit(cell.left() + cell.width() - .01, cell.top() + cell.height() - .01)
                              == cell.id());
                    }
                  }
                  if (type == 3 || h >= 320) check(any);
                }
    var bar =
        StripLayout.fit(
            StripLayout.actions(StripLayout.DEFAULT, false),
            false,
            0,
            480,
            270,
            152,
            52,
            176,
            166,
            false,
            0);
    check(
        bar.hit(80, 8) == StripLayout.MULTI
            && bar.hit(148, 8) == StripLayout.BUFF
            && bar.hit(156, 8) == StripLayout.MORE);
    System.out.println(
        "PASS toolbar presets, ordering, empty configuration, container filtering, multi-select and"
            + " "
            + checks
            + " layouts with exact hit bounds");
    for (int rows = 3; rows <= 20; rows++)
      for (int height : new int[] {240, 360, 480, 720})
        for (int width : new int[] {320, 480, 854, 1280}) {
          var shelf = Shelf.layout(width, height, (width - 176) / 2, rows - 3, rows, true);
          check(shelf.count() == rows && shelf.first() == 0);
          for (int id = 9; id < Rows.end(rows); id++) {
            int x = shelf.left(id) + shelf.unit() / 2, y = shelf.top(id) + shelf.unit() / 2;
            check(x >= 0 && x < width && y >= 0 && y < height && shelf.cell(x, y) == id);
          }
        }
    System.out.println(
        "PASS expanded side panel shows all 3-20 rows at once, all cells reachable including row"
            + " 20");
  }
}
