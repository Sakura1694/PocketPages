package dev.pages;

import static dev.pages.ConsumableEffects.*;
import static dev.pages.Regression.check;

import java.util.*;
import net.minecraft.nbt.*;

final class EditorCheck {
  static CompoundTag tag(int level, int seconds) {
    var tag = new CompoundTag();
    tag.m_128344_("Amplifier", (byte) (level - 1));
    tag.m_128405_("Duration", PlayerRules.ticks(seconds));
    return tag;
  }

  static void run() {
    var rows = new ArrayList<Choices.Entry>();
    for (int i = 0; i < 101; i++) rows.add(new Choices.Entry("test:item_" + i, "entry " + i));
    var list = new Choices(rows);
    list.filter("test:");
    for (int first = 0; first <= 93; first++) {
      list.scrollTo(first);
      list.selected = list.row(4);
      var keep = list.selected;
      list.prioritize(Comparator.comparingInt(e -> e == keep ? 0 : 1));
      list.retainVisible(e -> true);
      check(list.first == first && list.row(4) == keep && list.selected == keep);
    }
    list.retainVisible(e -> !e.equals(rows.get(97)));
    check(list.first == 92 && list.selected == null && list.row(7) == rows.get(100));
    list.retainVisible(e -> false);
    check(list.first == 0 && list.row(0) == null);
    int[] count = {0};
    var field = new FieldChanges("1", () -> count[0]++);
    for (String s : List.of("1", "1", "1", "12", "12", "120", "120")) field.accept(s);
    check(count[0] == 2);
    var session = new EditSession();
    for (boolean end : new boolean[] {true, false}) {
      int t = session.start(end, 500);
      check(
          session.poll(new EditSession.Reply(t - 1, true, 1), 1, 501) == EditSession.Result.WAIT
              && session.busy());
      check(
          session.poll(new EditSession.Reply(t, true, 1), 1, 502)
              == (end ? EditSession.Result.FINISHED : EditSession.Result.SAVED));
      t = session.start(end, 500);
      check(session.poll(new EditSession.Reply(t, true, 2), 1, 501) == EditSession.Result.CHANGED);
      t = session.start(end, 500);
      check(
          session.poll(new EditSession.Reply(t, false, 1), 1, 501) == EditSession.Result.REJECTED);
      session.start(end, 500);
      check(session.poll(null, 1, 10500) == EditSession.Result.TIMEOUT && !session.busy());
    }
    System.out.println(
        "PASS 94 scroll positions, filtered removals, caret-only notifications,"
            + " stale/rejected/changed writes and timeout");
    check(
        valid(1, -1, false)
            && valid(128, PlayerRules.MAX_SECONDS, false)
            && valid(8, 0, true)
            && valid(0, 0, false));
    for (double level : new double[] {-1, 1.25, 129, Double.NaN, Double.POSITIVE_INFINITY})
      check(!valid(level, 1, false));
    check(
        !valid(9, 1, true)
            && !valid(2, 0, false)
            && !valid(2, -2, false)
            && !valid(2, PlayerRules.MAX_SECONDS + 1, false));
    for (String key : List.of(POTION, FOOD)) {
      var data = new CompoundTag();
      data.m_128359_("Potion", "minecraft:strong_swiftness");
      ListTag foreign = new ListTag();
      foreign.add(tag(5, 23));
      data.m_128365_(key, foreign);
      var old = data.m_6426_();
      check(replace(data, key, "minecraft:speed", tag(2, 180)));
      check(replace(data, key, "other:boost", tag(128, -1)));
      check(read(data, key).size() == 2);
      check(read(data, key).get("other:boost").equals(new Value(128, -1)));
      check(replace(data, key, "minecraft:speed", tag(3, 60)));
      check(read(data, key).get("minecraft:speed").equals(new Value(3, 60)));
      check(data.m_128437_(key, 10).size() == 3);
      check(replace(data, key, "other:boost", null) && read(data, key).size() == 1);
      check(replace(data, key, null, null) && old.equals(data));
      var malformed = new CompoundTag();
      var array = new ListTag();
      array.add(StringTag.m_129297_("other"));
      malformed.m_128365_(key, array);
      check(
          !replace(malformed, key, "test:x", tag(1, 1)) && array.equals(malformed.m_128423_(key)));
    }
    System.out.println(
        "PASS effect limits, time conversion, multiple effects, NBT round trips, external potion"
            + " effects preserved on reset");
  }
}
