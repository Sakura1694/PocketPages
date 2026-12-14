package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.eventbus.api.Event;

final class Storage {
    static int size(CompoundTag d) {
        return Limits.pages(d.getInt("pages"));
    }

    static int factor(CompoundTag d, int page) {
        return Limits.factor(d.getInt("factor" + page));
    }

    static int rows(CompoundTag d, int page) {
        return Rows.count(d.getInt("rows" + page));
    }

    static int first(CompoundTag d, int page) {
        return Rows.clamp(d.getInt("first" + page), rows(d, page));
    }

    static int slot(CompoundTag d, int page, int i) {
        return (page == d.getInt("active")) ? Rows.physical(i, first(d, page)) : -1;
    }

    static int base(ItemStack s) {
        return Math.min(64, s.getMaxStackSize());
    }

    static int cap(ItemStack s, int multiplier) {
        return Limits.cap(base(s), multiplier);
    }

    static CompoundTag extra(CompoundTag d, int page) {
        return d.getCompound("extra" + page);
    }

    static int units(CompoundTag d, int page, int i) {
        return extra(d, page).getCompound(Integer.toString(i)).getInt("Units");
    }

    static ItemStack physical(ServerPlayer p, CompoundTag d, int page, int i) {
        int physical = slot(d, page, i);
        if (physical >= 0) return p.getInventory().getItem(physical);
        CompoundTag saved = d.getCompound("p" + page);
        String key = Integer.toString(i);
        return saved.contains(key) ? ItemStack.of(saved.getCompound(key)) : ItemStack.EMPTY;
    }

    static ItemStack read(ServerPlayer p, CompoundTag d, int page, int i) {
        ItemStack visible = physical(p, d, page, i);
        if (!d.contains("extra" + page)) return visible;
        CompoundTag stored = extra(d, page).getCompound(Integer.toString(i));
        if (stored.isEmpty()) return visible;
        ItemStack template = ItemStack.of(stored);
        if (template.isEmpty() || (!visible.isEmpty() && !ItemStack.isSameItemSameTags(template, visible))) return null;
        template.setCount(visible.getCount() + stored.getInt("Units"));
        return template;
    }

    static void write(ServerPlayer p, CompoundTag d, int page, int i, ItemStack logical) {
        String key = Integer.toString(i);
        int visible = Math.min(base(logical), logical.getCount());
        ItemStack front = logical.copyWithCount(visible);
        CompoundTag reserve = extra(d, page);
        if (logical.getCount() > visible) {
            CompoundTag t = logical.copyWithCount(1).save(new CompoundTag());
            t.putInt("Units", logical.getCount() - visible);
            reserve.put(key, t);
            d.put("extra" + page, reserve);
        } else {
            reserve.remove(key);
            if (reserve.isEmpty()) d.remove("extra" + page);
        }

        int physical = slot(d, page, i);
        if (physical >= 0) {
            p.getInventory().setItem(physical, front);
        } else {
            CompoundTag saved = d.getCompound("p" + page);
            if (front.isEmpty()) {
                saved.remove(key);
            } else {
                saved.put(key, front.save(new CompoundTag()));
            }
            if (saved.isEmpty()) {
                d.remove("p" + page);
            } else {
                d.put("p" + page, saved);
            }
        }
    }

    static boolean occupied(ServerPlayer p, CompoundTag d, int page) {
        if (!extra(d, page).isEmpty() || !d.getCompound("p" + page).isEmpty()) return true;
        if (page == d.getInt("active")) {
            for (int i = 9; i < 36; i++) {
                if (!p.getInventory().getItem(i).isEmpty()) return true;
            }
        }
        return false;
    }

    static int occupiedTail(ServerPlayer p, CompoundTag d, int page, int keep) {
        CompoundTag saved = d.getCompound("p" + page);
        CompoundTag reserve = extra(d, page);
        for (int i = Rows.end(keep); i < Rows.end(rows(d, page)); i++) {
            int physical = slot(d, page, i);
            String key = Integer.toString(i);
            if (saved.contains(key) || reserve.contains(key)
                    || (physical >= 0 && !p.getInventory().getItem(physical).isEmpty())) {
                return (i - 9) / 9 + 1;
            }
        }
        return 0;
    }

    static void refill(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer p)) return;
        if (!p.isAlive() || p.tickCount % 3 != 0) return;

        CompoundTag d = Pages.state(p);
        int page = d.getInt("active");
        if (!d.contains("extra" + page)) return;

        boolean changed = false;
        CompoundTag reserves = extra(d, page);
        int offset = first(d, page) * 9;
        for (int i = 9 + offset; i < 36 + offset; i++) {
            if (reserves.contains(Integer.toString(i))) {
                ItemStack visible = p.getInventory().getItem(i - offset);
                if (visible.isEmpty() || visible.getCount() < base(visible)) {
                    ItemStack total = read(p, d, page, i);
                    if (total != null && !total.isEmpty()) {
                        write(p, d, page, i, total);
                        changed = true;
                    }
                }
            }
        }
        if (changed) {
            p.getInventory().setChanged();
            p.containerMenu.broadcastChanges();
            Organize.sync(p, d);
        }
    }

    static void drop(ServerPlayer p, CompoundTag d, int page) {
        CompoundTag extras = extra(d, page);
        for (String key : extras.getAllKeys()) {
            CompoundTag t = extras.getCompound(key);
            ItemStack s = ItemStack.of(t);
            if (s.isEmpty() || EnchantmentHelper.hasVanishingCurse(s)) continue;
            int left = t.getInt("Units");
            while (left > 0) {
                int n = Math.min(left, Math.max(1, base(s)));
                p.drop(s.copyWithCount(n), true, false);
                left -= n;
            }
        }
        d.remove("extra" + page);
    }

    static void pickup(EntityItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (!p.isAlive() || p.isSpectator() || event.getResult() != Event.Result.DEFAULT) return;

        ItemEntity entity = event.getItem();
        ItemStack incoming = entity.getItem();
        if (incoming.isEmpty() || entity.hasPickUpDelay() || entity.isRemoved() || incoming.getCount() > base(incoming)) return;

        CompoundTag d = Pages.state(p);
        int active = d.getInt("active");
        int group = ItemClassifier.classify(incoming);

        if (!d.contains("routing")) {
            boolean routing = false;
            for (int j = 0; j < size(d); j++) {
                if (Organize.priorities(d, j) != 0) routing = true;
            }
            d.putBoolean("routing", routing);
        }

        boolean expanded = (rows(d, active) > Rows.MIN);
        if (!d.getBoolean("routing") && factor(d, active) == 1 && !expanded) return;

        boolean routed = false;
        for (int i = 0; i < size(d); i++) {
            if (PageDraft.matches(Organize.priorities(d, i), group)) {
                routed = true;
                break;
            }
        }
        if (!routed && factor(d, active) == 1 && !expanded) return;

        CompoundTag tag = new CompoundTag();
        entity.addAdditionalSaveData(tag);
        if (tag.hasUUID("Owner") && !tag.getUUID("Owner").equals(p.getUUID())) return;

        for (int n = routed ? 0 : size(d); n <= size(d); n++) {
            boolean fallback = (n == size(d));
            int page = fallback ? active : n;
            if (fallback ? (factor(d, page) == 1 && !expanded) : !PageDraft.matches(Organize.priorities(d, page), group)) {
                continue;
            }
            if (!d.getBoolean("frozen" + page) && insert(p, d, page, incoming, (!fallback || expanded))) {
                int amount = incoming.getCount();
                ItemStack picked = incoming.copy();
                event.setCanceled(true);
                incoming.setCount(0);
                ForgeEventFactory.firePlayerItemPickupEvent(p, entity, picked.copy());
                p.take(entity, amount);
                entity.discard();
                incoming.setCount(amount);
                p.awardStat(Stats.ITEM_PICKED_UP.get(picked.getItem()), amount);
                p.onItemPickup(entity);
                p.getInventory().setChanged();
                if (page == active) Organize.sync(p, d);
                return;
            }
        }
    }

    static boolean insert(ServerPlayer p, CompoundTag d, int page, ItemStack incoming, boolean allowEmpty) {
        int end = Rows.end(rows(d, page));
        int[] amounts = Transfer.plan(end, incoming.getCount(), cap(incoming, factor(d, page)), allowEmpty, i -> {
            if (Organize.lockedAt(d, page, i)) return -1;
            ItemStack s = read(p, d, page, i);
            if (s == null) return -1;
            if (s.isEmpty()) {
                return (slot(d, page, i) >= 0 || !d.getCompound("p" + page).contains(Integer.toString(i))) ? 0 : -1;
            }
            return ItemStack.isSameItemSameTags(s, incoming) ? s.getCount() : -1;
        });
        if (amounts == null) return false;
        for (int i = 9; i < end; i++) {
            if (amounts[i] > 0) write(p, d, page, i, incoming.copyWithCount(amounts[i]));
        }
        return true;
    }

    static String transfer(ServerPlayer p, Pages.Move a) {
        AbstractContainerMenu menu = p.containerMenu;
        if (!p.isAlive() || p.isSpectator() || !Pages.canNavigate(p, a.container())) {
            return "界面已变化，请重新打开";
        }
        CompoundTag d = Pages.state(p);
        int page = d.getInt("active");
        int offset = first(d, page);
        boolean cursor = (a.slot() == -1);
        if (!Transfer.valid(size(d), page, offset, a.source(), a.first(), a.dest(), a.slot())
                || (!cursor && (menu != p.inventoryMenu || !menu.getCarried().isEmpty()))) {
            return "页码或物品已变化，请重试";
        }
        if (d.getBoolean("frozen" + a.dest())) return "目标页已锁定";

        int cell = Rows.logical(a.slot(), offset);
        ItemStack front = cursor ? menu.getCarried() : p.getInventory().getItem(a.slot());
        if (front.isEmpty() || Pages.fingerprint(front) != a.check() || (!cursor && units(d, page, cell) != a.extra())) {
            return "物品已变化，请重试";
        }
        if (!cursor && Organize.lockedAt(d, page, cell)) return "请先解锁来源页或格子";

        ItemStack stack = cursor ? front : read(p, d, page, cell);
        if (stack == null) return "请先移开占用储备格的物品";
        if (!insert(p, d, a.dest(), stack, true)) return "目标页可用空间不足，未移动";

        if (cursor) {
            menu.setCarried(ItemStack.EMPTY);
        } else {
            write(p, d, page, cell, ItemStack.EMPTY);
        }
        p.getInventory().setChanged();
        menu.broadcastChanges();
        Organize.sync(p, d, "已移至第 " + (a.dest() + 1) + " 页");
        return "";
    }
}
