package dev.pages;

import static dev.pages.Regression.check;

import java.util.*;

final class GesturesCheck {
  static void run() {
    QuickSortButtons buttons = new QuickSortButtons(159, 10);
    check(buttons.left(0) == 130 && buttons.left(2) == 150);
    for (int i = 0; i < 3; i++) {
      int x = buttons.left(i);
      check(buttons.hit(x, 10) == i && buttons.hit(x + 8.99, 18.99) == i);
      check(buttons.hit(x + 9, 10) == -1 && buttons.hit(x, 19) == -1);
    }
    for (int unit : new int[] {2, 7, 12, 18})
      for (int columns : new int[] {3, 9}) {
        Shelf shelf = new Shelf(12, 23, unit, columns, 0, 20);
        int first = 9 + 11 * 9;
        int last = first + columns - 1;
        int y = shelf.top(first) + unit / 2;
        List<Integer> visited = new ArrayList<>();
        SwipePath path = new SwipePath(shelf.left(first) + 1, y, false);
        path.move(shelf.left(last) + 1, y, shelf::cell, visited::add);
        path.move(shelf.left(first) + 1, y, shelf::cell, visited::add);
        path.move(5, 4, (x, t) -> 256, visited::add);
        check(visited.size() == columns);
        for (int i = 0; i < columns; i++) check(visited.get(i) == first + i);
      }
    List<Integer> hits = new ArrayList<>();
    SwipePath hot = new SwipePath(0, 0, 0);
    hot.move(161, 0, (x, y) -> (int) x / 18, hits::add);
    hot.move(0, 0, (x, y) -> (int) x / 18, hits::add);
    hot.move(200, 0, (x, y) -> 9, hits::add);
    check(hits.equals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8)));
    hits.clear();
    SwipePath take = new SwipePath(0, 0, true);
    take.move(53, 0, (x, y) -> 256 + (int) x / 18, hits::add);
    take.move(0, 0, (x, y) -> 9, hits::add);
    check(hits.equals(List.of(256, 257, 258)));
    System.out.println(
        "PASS quick-sort button hit boxes, fast sweeps, 3/9 columns, reverse paths and direction"
            + " guard");
    SplitPlan demo = new SplitPlan(64, 64);
    for (int i = 9; i < 19; i++) demo.add(i, 0);
    check(demo.preview() && demo.count(11) == 6 && demo.remainder() == 4);
    SplitPlan capped = new SplitPlan(16, 16);
    capped.add(9, 15);
    capped.add(9, 8);
    capped.add(10, 16);
    capped.add(11, 0);
    check(
        capped.capped(9)
            && capped.count(9) == 16
            && capped.count(11) == 8
            && capped.remainder() == 7);
    Random rng = new Random(212);
    for (int limit : new int[] {1, 16, 64})
      for (int total = 1; total <= limit; total++)
        for (int t = 0; t < 50; t++) {
          SplitPlan plan = new SplitPlan(total, limit);
          int[] before = new int[189];
          for (int i = 9; i < 189; i++) {
            before[i] = rng.nextInt(limit + 1);
            plan.add(i, before[i]);
          }
          int sum = plan.remainder();
          check(sum >= 0 && plan.cells().length <= total);
          for (int id : plan.cells()) {
            check(plan.count(id) > before[id] && plan.count(id) <= limit);
            sum += plan.count(id) - before[id];
          }
          check(sum == total);
        }
    System.out.println(
        "PASS 4050 split cases, preview/remainder, full cells, duplicates and stack limits");
    var weak = new Choices.Entry("minecraft:weakness", "虚弱");
    var speed = new Choices.Entry("minecraft:speed", "速度");
    var lucky = new Choices.Entry("other:lucky", "幸运");
    var others = new Choices.Entry("other:unknown", "其他");
    List<Choices.Entry> order = new ArrayList<>(List.of(weak, speed, others, lucky));
    order.sort(
        ChoiceOrder.effects(
            Set.of(speed.id(), lucky.id()), new EffectPins(List.of(weak.id(), lucky.id()))));
    check(order.equals(List.of(lucky, speed, weak, others)));
    check(ChoiceOrder.enchant(true, true, false) < ChoiceOrder.enchant(true, false, false));
    check(ChoiceOrder.enchant(true, false, false) < ChoiceOrder.enchant(false, true, false));
    check(ChoiceOrder.attribute(true, 4, 4, 2) < ChoiceOrder.attribute(true, 1, 1, 2));
    check(ChoiceOrder.attribute(true, 0, 0, 2) < ChoiceOrder.attribute(false, 4, 4, 2));
    Choices choices = new Choices(order);
    choices.prioritize(Comparator.comparingInt(e -> e.equals(speed) ? 0 : 1));
    choices.filter("", e -> !e.equals(others));
    check(choices.matches.equals(List.of(speed, lucky, weak)));
    System.out.println(
        "PASS item applicability, supported attributes, slot priority, effects, pins and filters");
  }
}
