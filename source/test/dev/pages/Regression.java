package dev.pages;

import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import java.util.*;
import java.util.jar.JarFile;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;

public class Regression {
  static void check(boolean ok) {
    if (!ok) throw new AssertionError();
  }

  static CompoundTag old(int quantity, String id) {
    CompoundTag tag = new CompoundTag();
    tag.m_128359_("id", id);
    tag.m_128405_("Units", quantity);
    tag.m_128344_("Count", (byte) 1);
    CompoundTag custom = new CompoundTag();
    custom.m_128359_("Name", "test-custom-data");
    tag.m_128365_("tag", custom);
    return tag;
  }

  static void add(CompoundTag d, String key, int cell, CompoundTag value) {
    CompoundTag extra = d.m_128469_(key);
    extra.m_128365_("" + cell, value);
    d.m_128365_(key, extra);
  }

  static int restored(CompoundTag d, int first, int max) {
    int sum = 0;
    for (int i = first; i < Storage.size(d); i++) {
      CompoundTag page = d.m_128469_("p" + i);
      for (String k : page.m_128431_()) {
        CompoundTag item = page.m_128469_(k);
        int n = item.m_128451_("Count");
        check(n > 0 && n <= max && !item.m_128441_("Units") && !item.m_128441_("Large"));
        check("test-custom-data".equals(item.m_128469_("tag").m_128461_("Name")));
        check(Integer.parseInt(k) >= 9 && Integer.parseInt(k) < Rows.end(Storage.rows(d, i)));
        sum += n;
      }
    }
    return sum;
  }

  static void migration() {
    for (boolean modern : new boolean[] {true, false})
      for (int cap : new int[] {1, 16, 64})
        for (int units : new int[] {1, 36, 64, 128, 513}) {
          CompoundTag d = new CompoundTag();
          d.m_128405_("pages", 5);
          d.m_128405_("active", 2);
          d.m_128405_("factor2", 8);
          if (modern) {
            ListTag list = new ListTag();
            CompoundTag entry = new CompoundTag();
            entry.m_128405_("start", 0);
            entry.m_128405_("rows", 5);
            entry.m_128405_("factor", 4);
            list.add(entry);
            d.m_128365_("layout", list);
          }
          add(d, "p0", 10, old(0, "normal"));
          add(d, "extra0", 10, old(units, "test"));
          add(d, "extra-1", 0, old(2, "test"));
          CompoundTag copy = d.m_6426_();
          var r = LegacyMigration.prepare(d, x -> cap);
          check(!r.pending() && !r.unreadable() && copy.equals(d));
          CompoundTag next = r.data();
          check(
              !next.m_128441_("extra0")
                  && !next.m_128441_("extra-1")
                  && !next.m_128441_("factor2"));
          check(next.m_128451_("active") == 2 && next.m_128469_("p0").equals(d.m_128469_("p0")));
          check(restored(next, 5, cap) == units + 2);
          check(LegacyMigration.prepare(next, x -> cap).data() == next);
          check(Layout.directory(next).get(5).rows() == 20);
        }
    CompoundTag d = new CompoundTag();
    CompoundTag huge = old(98765, "test");
    BigInteger n = BigInteger.TEN.pow(100);
    huge.m_128359_("Large", n.toString());
    add(d, "extra1", 9, huge);
    var result = LegacyMigration.prepare(d, x -> 64);
    check(result.pending() && result.stacks() == LegacyMigration.MAX_STACKS);
    BigInteger left =
        new BigInteger(result.data().m_128469_("extra1").m_128469_("9").m_128461_("Large"));
    check(n.subtract(left).intValueExact() == restored(result.data(), 5, 64));
    d = new CompoundTag();
    add(d, "extra0", 10, old(542, "test"));
    var batch = LegacyMigration.prepare(d, x -> 1);
    var end = LegacyMigration.prepare(batch.data(), x -> 1);
    check(batch.pending() && !end.pending() && restored(end.data(), 5, 1) == 542);
    d = new CompoundTag();
    add(d, "extra0", 11, old(100, "missing"));
    check(LegacyMigration.prepare(d, x -> 0).data().equals(d));
    check(
        LegacyMigration.prepare(
                d,
                x -> {
                  throw new IllegalArgumentException();
                })
            .unreadable());
    d.m_128469_("extra0").m_128469_("11").m_128359_("Large", "invalid");
    check(LegacyMigration.prepare(d, x -> 64).data().equals(d));
    System.out.println(
        "PASS migration: 30 combinations, huge quantities, partial/repeated login, invalid data and"
            + " missing items");
  }

  static class Pile {
    int kind, n;

    Pile(int k, int n) {
      this.kind = k;
      this.n = n;
    }

    int cap() {
      return switch (kind % 3) {
        case 0 -> 1;
        case 1 -> 16;
        default -> 64;
      };
    }
  }

  static int[] counts(List<Pile> a) {
    int[] result = new int[12];
    for (Pile p : a)
      if (p != null) {
        check(p.n > 0 && p.n <= p.cap());
        result[p.kind] += p.n;
      }
    return result;
  }

  static void packing() {
    Random rng = new Random(202604);
    Packing<Pile> pack =
        new Packing<>(
            (a, b) -> a.kind == b.kind,
            x -> x.n,
            Pile::cap,
            (x, n) -> x.n = n,
            x -> new Pile(x.kind, x.n),
            x -> x.kind);
    for (int run = 0; run < 1000; run++) {
      List<Pile> items = new ArrayList<>();
      int[] prefs = new int[54];
      for (int i = 0; i < prefs.length; i++) {
        Pile x = new Pile(rng.nextInt(12), 0);
        x.n = 1 + rng.nextInt(x.cap());
        items.add(rng.nextInt(4) == 0 ? null : x);
        prefs[i] = rng.nextInt(16);
      }
      int[] before = counts(items);
      var sorted = pack.sort(items, Comparator.comparingInt(x -> x.kind), prefs, x -> x.kind + 1);
      check(sorted != null && Arrays.equals(before, counts(sorted)));
      pack.transfer(
          items.subList(0, 27), items.subList(27, 54), rng.nextBoolean(), rng.nextBoolean());
      check(Arrays.equals(before, counts(items)));
    }
    check(Transfer.plan(11, 65, 64, true, i -> i == 9 ? 64 : 0) == null);
    int[] move = Transfer.plan(12, 65, 64, true, i -> i == 9 ? 60 : 0);
    check(move[9] == 64 && move[10] == 61 && move[11] == 0);
    check(pack.batch(List.of(new Pile(1, 16)), List.of(new Pile(1, 1)), 0) == null);
    System.out.println("PASS 1000 randomized sorting and transfer checks, capacity refusals");
  }

  static void pages() {
    for (int a = 0; a <= 17; a++)
      for (int b = 0; b <= 17; b++) {
        Integer[] slots = new Integer[36];
        Map<Integer, Integer> saved = new HashMap<>();
        for (int i = 9; i < 189; i++) {
          int pos = Rows.physical(i, a);
          if (pos >= 0) slots[pos] = i;
          else saved.put(i, i);
        }
        Rows.move(
            true,
            a,
            b,
            new Integer[27],
            i -> slots[i],
            saved::get,
            saved::put,
            saved::remove,
            (i, n) -> slots[i] = n);
        for (int i = 9; i < 189; i++) {
          int pos = Rows.physical(i, b);
          check(pos < 0 ? saved.get(i) == i : slots[pos] == i && !saved.containsKey(i));
        }
      }
    var u = new UndoHistory<Object, Object, String>(String::equals);
    Object player = new Object(), menu = new Object();
    u.record(player, menu, "before", "after");
    check(
        u.take(player, menu, "changed") == null
            && "before".equals(u.take(player, menu, "after"))
            && !u.has(player));
    for (int cap : new int[] {1, 16, 64}) {
      check(StackSize.parse("" + cap) == cap && StackSize.parse("" + (cap + 1)) == cap + 1);
      for (String bad : List.of("0", "-1", " 1", "x", "", "1.5")) check(StackSize.parse(bad) == 0);
    }
    List<Integer> box = new ArrayList<>(List.of(5, 6));
    check(
        !VerifiedWrites.commit(
            List.of(1, 2),
            box::get,
            (i, v) -> {
              if (i != 1) box.set(i, v);
            },
            x -> x,
            Integer::equals));
    check(box.equals(List.of(5, 6)));
    System.out.println("PASS container rollback after a rejected write");
    System.out.println("PASS 324 scroll transitions, undo guards, count limits");
  }

  static void network() {
    Directory d = new Directory(10);
    d.assign(3, 8, new PageDraft.Entry("测试", 31, 20));
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    PageNetwork.encodePages(buf, d);
    check(PageNetwork.decodePages(buf).equals(d) && buf.readableBytes() == 0);
    buf.release();
    System.out.println("PASS page settings packet round trip");
  }

  public static void main(String[] args) throws Exception {
    try (var jar = new JarFile(args[0])) {
      int n = 0;
      for (var e : Collections.list(jar.entries()))
        if (e.getName().endsWith(".class")) {
          Class.forName(
                  e.getName().replace('/', '.').replace(".class", ""),
                  false,
                  Regression.class.getClassLoader())
              .getDeclaredMethods();
          n++;
        }
      System.out.println("PASS class verification: " + n);
      DistCheck.run(jar);
    }
    LayoutCheck.run();
    pages();
    GesturesCheck.run();
    CategoryCheck.run();
    EditorCheck.run();
    packing();
    migration();
    network();
  }
}
