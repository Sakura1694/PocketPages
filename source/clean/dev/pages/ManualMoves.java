package dev.pages;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/** Only a verified page -> cursor -> different page movement can suggest a binding. */
public final class ManualMoves implements AutoCloseable {
  private record Origin(int menu, int page, ItemStack sample) {}

  private record Cell(int page, int index) {}

  private static final Map<ServerPlayer, Origin> origins = new WeakHashMap<>();
  private static final ThreadLocal<ManualMoves> current = new ThreadLocal<>();
  private final ServerPlayer player;
  private final CompoundTag data;
  private final int page;
  private final ItemStack hand;
  private final Origin source;
  private final ManualMoves parent;
  private final Map<Cell, ItemStack> before = new LinkedHashMap<>();

  static void clear(ServerPlayer p) {
    origins.remove(p);
  }

  static void closed(net.minecraftforge.event.entity.player.PlayerContainerEvent.Close e) {
    if (e.getEntity() instanceof ServerPlayer p) clear(p);
  }

  private static boolean same(ItemStack a, ItemStack b) {
    return !a.m_41619_() && !b.m_41619_() && ItemStack.m_150942_(a, b);
  }

  private static int count(ItemStack a, ItemStack match) {
    return same(a, match) ? a.m_41613_() : 0;
  }

  static ManualMoves start(ServerPlayer p, CompoundTag d) {
    return new ManualMoves(p, d);
  }

  private ManualMoves(ServerPlayer p, CompoundTag d) {
    player = p;
    data = d;
    page = d.m_128451_("active");
    hand = p.f_36096_.m_142621_().m_41777_();
    Origin prev = origins.get(p);
    source =
        prev != null && prev.menu == p.f_36096_.f_38840_ && same(prev.sample, hand) ? prev : null;
    parent = current.get();
    current.set(this);
  }

  void visible(int slot) {
    if (slot >= 9 && slot < 36)
      before.put(
          new Cell(page, Rows.logical(slot, Storage.first(data, page))),
          player.m_150109_().m_8020_(slot).m_41777_());
  }

  public static void beginClick(
      AbstractContainerMenu menu, Player actor, int slot, ClickType type) {
    if (!(actor instanceof ServerPlayer p) || p.f_36096_ != menu || !p.m_6084_() || p.m_5833_())
      return;
    if (type != ClickType.PICKUP && type != ClickType.QUICK_CRAFT && type != ClickType.PICKUP_ALL)
      return;
    if (!Pages.canNavigate(p, menu.f_38840_)) return;
    var watch = start(p, PageInventory.state(p));
    if (type == ClickType.PICKUP) {
      if (slot >= 0 && slot < menu.f_38839_.size()) {
        var cell = menu.m_38853_(slot);
        if (PlayerSlots.belongs(cell, p)) watch.visible(cell.getSlotIndex());
      }
    } else for (int i = 9; i < 36; i++) watch.visible(i);
  }

  public static void endClick(AbstractContainerMenu menu, Player actor) {
    ManualMoves m = current.get();
    if (m != null && m.player == actor) m.close();
  }

  static void beforeWrite(ServerPlayer p, CompoundTag d, int page, int cell) {
    ManualMoves m = current.get();
    if (m == null || m.player != p || m.data != d || cell < 9) return;
    m.before.computeIfAbsent(new Cell(page, cell), k -> Storage.read(p, d, page, cell).m_41777_());
  }

  Map<Integer, List<ItemStack>> finish() {
    if (parent == null) current.remove();
    else current.set(parent);
    ItemStack now = player.f_36096_.m_142621_();
    boolean outgoing = source != null && count(now, hand) < hand.m_41613_();
    boolean incoming = !now.m_41619_() && count(hand, now) < now.m_41613_();
    if (now.m_41619_() || incoming || source == null) clear(player);
    if (!outgoing && !incoming) return Map.of();
    Map<Integer, List<ItemStack>> offers = new LinkedHashMap<>();
    for (var e : before.entrySet()) {
      Cell c = e.getKey();
      ItemStack old = e.getValue(), after = Storage.read(player, data, c.page, c.index);
      if (incoming && c.page == page && count(old, now) > count(after, now))
        origins.put(player, new Origin(player.f_36096_.f_38840_, c.page, now.m_255036_(1)));
      if (outgoing && source.page != c.page && count(after, hand) > count(old, hand))
        offers.computeIfAbsent(c.page, k -> new ArrayList<>()).add(after);
    }
    return offers;
  }

  public void close() {
    finish().forEach((dest, items) -> PageBindings.offer(player, data, dest, items));
  }
}
