package dev.pages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;

final class ShelfOps {
  private record Candidate(int cell, int count) {}

  record Request(int op, int menu, int page, boolean single, int[] targets) {
    static void register() {
      Pages.NET
          .messageBuilder(Request.class, 17, NetworkDirection.PLAY_TO_SERVER)
          .encoder(
              (a, b) -> {
                b.writeByte(a.op).writeInt(a.menu).writeInt(a.page).writeBoolean(a.single);
                b.m_130089_(a.targets);
              })
          .decoder(
              b ->
                  new Request(
                      b.readUnsignedByte(),
                      b.readInt(),
                      b.readInt(),
                      b.readBoolean(),
                      b.m_130116_(180)))
          .consumerMainThread(
              (a, c) -> {
                ServerPlayer p = c.get().getSender();
                if (p == null || !p.m_6084_() || p.m_5833_() || !Pages.canNavigate(p, a.menu))
                  return;
                try (Undo ignored = Undo.start(p, true)) {
                  var data = PageInventory.state(p);
                  try (ManualMoves watch = ManualMoves.start(p, data)) {
                    a.execute(p, data);
                  }
                }
              })
          .add();
    }

    private void execute(ServerPlayer p, CompoundTag d) {
      if (targets.length == 0 || page != d.m_128451_("active")) return;
      int end = Rows.end(Storage.rows(d, page));
      ItemStack held = p.f_36096_.m_142621_();
      for (int cell : targets) {
        if (cell < 0 || cell >= end || cell < 9 && !PlayerSlots.canTouch(p, cell)) return;
        if (cell >= 9 && !held.m_41619_() && op != 3 && !PageFilter.allows(d, page, held)) {
          PageFilter.promptAdd(p, page, held);
          return;
        }
        if (cell >= 9
            && Storage.slot(d, page, cell) < 0
            && d.m_128469_("p" + page).m_128441_("" + cell)
            && Storage.read(p, d, page, cell).m_41619_()) return;
      }
      boolean changed =
          switch (op) {
            case 0 -> place(p, d, held);
            case 1 -> split(p, d, held);
            case 3 -> collect(p, d, held, end);
            default -> false;
          };
      if (changed) {
        p.m_150109_().m_6596_();
        p.f_36096_.m_182423_();
        Organize.sync(p, d);
      }
    }

    boolean split(ServerPlayer p, CompoundTag d, ItemStack held) {
      if (held.m_41619_() || targets.length < 2 || targets.length > held.m_41613_()) return false;
      SplitPlan plan = new SplitPlan(held.m_41613_(), Storage.base(held));
      for (int cell : targets) {
        if (cell < 9 || plan.contains(cell) || Organize.lockedAt(d, page, cell)) return false;
        ItemStack at = Storage.read(p, d, page, cell);
        if (!at.m_41619_() && !ItemStack.m_150942_(held, at)) return false;
        plan.add(cell, at.m_41613_());
        if (!plan.contains(cell)) return false;
      }
      for (int cell : targets) Storage.write(p, d, page, cell, held.m_255036_(plan.count(cell)));
      setRemainder(p, held, plan.remainder());
      return true;
    }

    private void setRemainder(ServerPlayer p, ItemStack held, int remaining) {
      if (remaining == 0) p.f_36096_.m_142503_(ItemStack.f_41583_);
      else held.m_41764_(remaining);
    }

    private boolean place(ServerPlayer p, CompoundTag d, ItemStack held) {
      if (held.m_41619_() || targets.length != 1) return false;
      int cell = targets[0];
      int total = held.m_41613_();
      ItemStack at = Storage.read(p, d, page, cell);
      if (at.m_41619_() || ItemStack.m_150942_(at, held)) {
        int put = Math.min(single ? 1 : total, Storage.base(held) - at.m_41613_());
        if (put <= 0) return false;
        Storage.write(p, d, page, cell, held.m_255036_(at.m_41613_() + put));
        setRemainder(p, held, total - put);
        return true;
      }
      if (single || total > Storage.base(held) || at.m_41613_() > Storage.base(at)) return false;
      Storage.write(p, d, page, cell, held);
      p.f_36096_.m_142503_(at.m_41777_());
      return true;
    }

    private boolean collect(ServerPlayer p, CompoundTag d, ItemStack held, int end) {
      int dest = targets[0];
      boolean inSlot = held.m_41619_();
      ItemStack item = inSlot ? Storage.read(p, d, page, dest) : held;
      if (item.m_41619_()) return false;
      int limit = Storage.base(item);
      int count = item.m_41613_();
      if (count >= limit) return false;
      List<Candidate> matches = new ArrayList<>();
      for (int i = 9; i < end; i++) {
        if (inSlot && i == dest || Organize.lockedAt(d, page, i)) continue;
        ItemStack other = Storage.read(p, d, page, i);
        if (!other.m_41619_() && other.m_41613_() <= limit && ItemStack.m_150942_(other, item))
          matches.add(new Candidate(i, other.m_41613_()));
      }
      matches.sort(Comparator.comparingInt(Candidate::count).thenComparingInt(Candidate::cell));
      for (Candidate c : matches) {
        int take = Math.min(c.count, limit - count);
        Storage.write(p, d, page, c.cell, item.m_255036_(c.count - take));
        count += take;
        if (count == limit) break;
      }
      if (count == item.m_41613_()) return false;
      if (inSlot) Storage.write(p, d, page, dest, item.m_255036_(count));
      else held.m_41764_(count);
      return true;
    }
  }
}
