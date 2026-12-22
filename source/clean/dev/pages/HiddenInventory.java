package dev.pages;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.entity.living.LivingGetProjectileEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;

final class HiddenInventory {
  private static final Map<ServerPlayer, HiddenInventory.Access> players = new WeakHashMap<>();
  private static List<ItemStack> hints = List.of();

  static void register() {
    Pages.NET
        .messageBuilder(HiddenInventory.Hints.class, 12, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (m, b) -> {
              b.m_130055_(m.main);
              b.m_130055_(m.off);
            })
        .decoder(b -> new HiddenInventory.Hints(b.m_130267_(), b.m_130267_()))
        .consumerMainThread((m, c) -> hints = List.of(m.main, m.off))
        .add();
  }

  static void clearClient() {
    hints = List.of();
  }

  static void changed(ServerPlayer p) {
    HiddenInventory.Access a = players.get(p);
    if (a != null) {
      a.invalidate();
    }
  }

  static void logout(ServerPlayer p) {
    PageInventory.state(p);
    players.remove(p);
  }

  static HiddenInventory.Cell find(ServerPlayer p, CompoundTag d, Predicate<ItemStack> accepts) {
    int active = d.m_128451_("active");
    LinkedHashSet<Integer> pages = new LinkedHashSet<>();
    pages.add(active);
    pages.addAll(Layout.used(d));

    for (int page : pages) {
      CompoundTag stored = d.m_128469_("p" + page);
      if (!stored.m_128456_()) {
        int hit =
            OffscreenSlots.find(
                Storage.rows(d, page),
                page == active,
                Storage.first(d, page),
                id -> {
                  if (!stored.m_128441_(id + "")) {
                    return false;
                  } else {
                    ItemStack stack = Storage.read(p, d, page, id);
                    return stack != null && !stack.m_41619_() && accepts.test(stack);
                  }
                });
        if (hit >= 9) {
          return new HiddenInventory.Cell(page, hit);
        }
      }
    }

    return null;
  }

  static ItemStack lookup(
      ServerPlayer p, CompoundTag d, HiddenInventory.Access a, Item item, boolean borrow) {
    if (item instanceof ProjectileWeaponItem use) {
      Predicate<ItemStack> accepts = use.m_6437_();
      HiddenInventory.Cell cell =
          a.matches
              .computeIfAbsent(item, k -> Optional.ofNullable(find(p, d, accepts)))
              .orElse(null);
      if (cell == null) {
        return ItemStack.f_41583_;
      } else {
        HiddenInventory.Offer existing = a.offers.get(cell);
        ItemStack stack = Storage.read(p, d, cell.page, cell.id);
        if (stack != null && !stack.m_41619_() && accepts.test(stack)) {
          ItemStack front = stack.m_255036_(Math.min(Storage.base(stack), stack.m_41613_()));
          if (borrow) {
            int total = stack.m_41613_();
            if (existing != null
                && ItemStack.m_41728_(existing.before, front)
                && existing.total == total) {
              return existing.live;
            }

            a.offers.put(cell, new HiddenInventory.Offer(cell, front.m_41777_(), front, total));
          }

          return front;
        } else {
          a.invalidate();
          return ItemStack.f_41583_;
        }
      }
    } else {
      return ItemStack.f_41583_;
    }
  }

  static void query(LivingGetProjectileEvent e) {
    if (e.getProjectileItemStack().m_41619_()) {
      Item item = e.getProjectileWeaponItemStack().m_41720_();
      if (item instanceof ProjectileWeaponItem use) {
        if (e.getEntity() instanceof ServerPlayer p) {
          CompoundTag d = PageInventory.state(p);
          HiddenInventory.Access a = players.computeIfAbsent(p, k -> new HiddenInventory.Access());
          ItemStack selected = lookup(p, d, a, item, true);
          if (!selected.m_41619_()) {
            e.setProjectileItemStack(selected);
          }
        } else if (e.getEntity() instanceof Player local
            && local.m_9236_().f_46443_
            && local.m_7578_()) {
          for (ItemStack hint : hints) {
            if (!hint.m_41619_() && use.m_6437_().test(hint)) {
              e.setProjectileItemStack(hint.m_41777_());
              break;
            }
          }
        }
      }
    }
  }

  static void settle(ServerPlayer p, CompoundTag d) {
    HiddenInventory.Access a = players.get(p);
    if (a != null && !a.offers.isEmpty()) {
      Iterator<HiddenInventory.Offer> it = a.offers.values().iterator();

      while (it.hasNext()) {
        HiddenInventory.Offer offer = it.next();
        int used = offer.before.m_41613_() - offer.live.m_41613_();
        if (used != 0) {
          it.remove();
          a.invalidate();
          int page = offer.cell.page;
          int id = offer.cell.id;
          if (used >= 0 && page < Storage.size(d) && Storage.slot(d, page, id) < 0) {
            ItemStack current = Storage.read(p, d, page, id);
            if (current != null
                && !current.m_41619_()
                && ItemStack.m_150942_(current, offer.before)) {
              int total = current.m_41613_();
              int left =
                  OffscreenSlots.debit(
                      offer.total, total, offer.before.m_41613_(), offer.live.m_41613_());
              if (left != total) {
                if (left == 0) {
                  Storage.write(p, d, page, id, ItemStack.f_41583_);
                } else if (left > 0) {
                  Storage.write(p, d, page, id, current.m_255036_(left));
                }
              }
            }
          }
        }
      }
    }
  }

  static void tick(PlayerTickEvent event) {
    if (event.player instanceof ServerPlayer p && p.m_6084_()) {
      HiddenInventory.Access a = players.computeIfAbsent(p, k -> new HiddenInventory.Access());
      if (!a.offers.isEmpty()) {
        PageInventory.state(p);
      }

      if (event.phase == Phase.END) {
        a.offers.clear();
        Item main = p.m_21205_().m_41720_();
        Item off = p.m_21206_().m_41720_();
        if (!(main instanceof ProjectileWeaponItem)) {
          main = null;
        }

        if (!(off instanceof ProjectileWeaponItem)) {
          off = null;
        }

        if (a.dirty || main != a.mainType || off != a.offType) {
          a.mainType = main;
          a.offType = off;
          a.dirty = false;
          a.matches.keySet().removeIf(k -> k != a.mainType && k != a.offType);
          CompoundTag d = PageInventory.state(p);
          ItemStack m = lookup(p, d, a, main, false);
          ItemStack o = lookup(p, d, a, off, false);
          if (a.initial || !ItemStack.m_41728_(m, a.main) || !ItemStack.m_41728_(o, a.off)) {
            a.initial = false;
            a.main = m;
            a.off = o;
            Pages.NET.send(PacketDistributor.PLAYER.with(() -> p), new HiddenInventory.Hints(m, o));
          }
        }
      }
    }
  }

  static final class Access {
    final Map<Item, Optional<HiddenInventory.Cell>> matches = new IdentityHashMap<>();
    final Map<HiddenInventory.Cell, HiddenInventory.Offer> offers = new HashMap<>();
    ItemStack main = ItemStack.f_41583_;
    ItemStack off = ItemStack.f_41583_;
    Item mainType;
    Item offType;
    boolean dirty = true;
    boolean initial = true;

    void invalidate() {
      this.dirty = true;
      this.matches.clear();
    }
  }

  record Cell(int page, int id) {}

  record Hints(ItemStack main, ItemStack off) {}

  record Offer(HiddenInventory.Cell cell, ItemStack before, ItemStack live, int total) {}
}
