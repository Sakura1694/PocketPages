package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;
import java.util.function.Consumer;

final class Organize {
    static final String[] modes = {"分类", "模组", "数量"};

    static final Packing<ItemStack> pack = new Packing<>(
        ItemStack::isSameItemSameTags,
        ItemStack::getCount,
        s -> Math.min(64, s.getMaxStackSize()),
        ItemStack::setCount,
        ItemStack::copy
    );

    static int group(ItemStack s) {
        return ItemClassifier.classify(s);
    }

    static int order(CompoundTag d, int page) {
        return d.contains("mode" + page) ? d.getInt("mode" + page) : d.getInt("mode");
    }

    static boolean lockedAt(CompoundTag d, int page, int slot) {
        return d.getBoolean("frozen" + page) || (d.getInt(Rows.lockKey(page, slot)) & Rows.bit(slot)) != 0;
    }

    static int mask(CompoundTag d, int page) {
        if (d.getBoolean("frozen" + page)) return -1;
        int mask = 0;
        int first = Storage.first(d, page);
        for (int i = 9; i < 36; i++) {
            if (lockedAt(d, page, Rows.logical(i, first))) mask |= 1 << (i - 9);
        }
        return mask;
    }

    static void trimLocks(CompoundTag d, int page, int rows) {
        for (int i = 9; i < Rows.end(Rows.MAX); i += 27) {
            int kept = Math.min(27, 9 + rows * 9 - i);
            String key = Rows.lockKey(page, i);
            if (kept <= 0) {
                d.remove(key);
            } else if (kept < 27) {
                d.putInt(key, d.getInt(key) & ((1 << kept) - 1));
            }
        }
    }

    static boolean locked(int mask, int i) {
        return (mask & (1 << (i - 9))) != 0;
    }

    static void sync(ServerPlayer p, CompoundTag d) {
        sync(p, d, "");
    }

    static void sync(ServerPlayer p, CompoundTag d, String status) {
        int page = d.getInt("active");
        ArrayList<String> names = new ArrayList<>();
        for (int i = 0; i < Storage.size(d); i++) {
            names.add(d.getString("name" + i));
        }
        int[] units = new int[27];
        if (d.contains("extra" + page)) {
            int first = Storage.first(d, page);
            for (int j = 9; j < 36; j++) {
                units[j - 9] = Storage.units(d, page, Rows.logical(j, first));
            }
        }
        Pages.NET.send(
            PacketDistributor.PLAYER.with(() -> p),
            new Pages.Index(
                page, mask(d, page), order(d, page), priorities(d, page),
                Storage.factor(d, page), Storage.rows(d, page), Storage.first(d, page),
                names, units, status
            )
        );
    }

    static int priorities(CompoundTag d, int page) {
        return d.contains("groups" + page)
            ? (d.getInt("groups" + page) & ItemClassifier.ALL_MASK)
            : PageDraft.bit(d.getInt("group" + page));
    }

    static String summary(int choices) {
        StringJoiner selected = new StringJoiner("、");
        for (int i = 1; i < ItemClassifier.GROUPS.length; i++) {
            if (PageDraft.matches(choices, i)) selected.add(ItemClassifier.GROUPS[i]);
        }
        return (choices == 0) ? ItemClassifier.GROUPS[0] : selected.toString();
    }

    static void settings(ServerPlayer p, Pages.Configure a) {
        if (p == null) return;
        CompoundTag d = Pages.state(p);
        ArrayList<PageDraft.Entry> entries = new ArrayList<>();
        String error = "";
        if (!p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu || !p.inventoryMenu.getCarried().isEmpty()) {
            error = "请先放下手上的物品再打开设置";
        } else if (a.entries().isEmpty() && a.selected() == -1) {
            for (int i = 0; i < Storage.size(d); i++) {
                entries.add(new PageDraft.Entry(
                    d.getString("name" + i), priorities(d, i), Storage.factor(d, i), Storage.rows(d, i)
                ));
            }
        } else {
            error = save(p, d, a);
        }
        Pages.NET.send(
            PacketDistributor.PLAYER.with(() -> p),
            new Pages.ConfigReply(a.request(), d.getInt("active"), entries, error)
        );
    }

    private static String save(ServerPlayer p, CompoundTag d, Pages.Configure a) {
        int old = Storage.size(d);
        int count = a.entries().size();
        if (count < 1 || count > Limits.MAX_PAGES || a.selected() < 0 || a.selected() >= count
                || a.entries().stream().anyMatch(v -> !v.valid())) {
            return "请检查页数、名称、分类与倍率";
        }
        int occupied = Limits.blocked(old, count, i -> Storage.occupied(p, d, i));
        if (occupied >= 0) return "请先清空第 " + (occupied + 1) + " 页";

        List<Runnable> repack = new ArrayList<>();
        for (int n = 0; n < Math.min(old, count); n++) {
            final int page = n;
            int factor = a.entries().get(n).factor();
            String prefix = "第" + (page + 1) + "页";
            int keep = a.entries().get(n).rows();
            if (keep < Storage.rows(d, page)) {
                int row = Storage.occupiedTail(p, d, page, keep);
                if (row > 0) return "请先清空" + prefix + "第" + row + "行";
            }
            if (factor < Storage.factor(d, page)) {
                Plan plan = new Plan();
                for (int k = 9; k < Rows.end(keep); k++) {
                    final int index = k;
                    ItemStack item = Storage.read(p, d, page, k);
                    if (item == null) return prefix + "有物品占用储备格";
                    if (item.isEmpty() && Storage.slot(d, page, k) < 0 && d.getCompound("p" + page).contains(Integer.toString(k))) {
                        return prefix + "存在无法读取的物品";
                    }
                    if (lockedAt(d, page, k)) {
                        if (item.getCount() > Storage.cap(item, factor)) return prefix + "有锁定格超出上限";
                    } else {
                        plan.add(item, 0, factor, value -> Storage.write(p, d, page, index, value));
                    }
                }
                List<ItemStack> result = plan.sorted(order(d, page));
                if (result == null) return prefix + "空间不足，无法降低倍率";
                repack.add(() -> plan.commit(result));
            }
        }
        repack.forEach(Runnable::run);

        int target = a.selected();
        Pages.swap(p, d, target, Rows.clamp(Storage.first(d, target), a.entries().get(target).rows()));
        boolean routing = false;
        for (int i = 0; i < count; i++) {
            PageDraft.Entry entry = a.entries().get(i);
            d.putString("name" + i, entry.name().strip().replaceAll("[\\p{Cntrl}§]", ""));
            d.putInt("groups" + i, entry.groups());
            d.remove("group" + i);
            d.putInt("factor" + i, entry.factor());
            d.putInt("rows" + i, entry.rows());
            d.putInt("first" + i, Rows.clamp(d.getInt("first" + i), entry.rows()));
            trimLocks(d, i, entry.rows());
            routing |= (entry.groups() != 0);
        }
        for (int i = count; i < old; i++) {
            trimLocks(d, i, 0);
            for (String prefix : List.of("name", "group", "groups", "factor", "mode", "rows", "first", "frozen", "p", "extra")) {
                d.remove(prefix + i);
            }
        }
        d.putInt("pages", count);
        d.putBoolean("routing", routing);
        p.getInventory().setChanged();
        p.inventoryMenu.broadcastChanges();
        sync(p, d, "saved");
        return "";
    }

    static void deposit(ServerPlayer p, CompoundTag d, int index) {
        int page = d.getInt("active");
        if (index < 9 || index >= 36 || Storage.factor(d, page) == 1) return;
        index = Rows.logical(index, Storage.first(d, page));
        ItemStack carried = p.containerMenu.getCarried();
        ItemStack dest = Storage.read(p, d, page, index);
        if (carried.isEmpty() || dest == null || dest.isEmpty() || !ItemStack.isSameItemSameTags(dest, carried)) return;
        int n = Math.min(carried.getCount(), Storage.cap(dest, Storage.factor(d, page)) - dest.getCount());
        if (n <= 0) return;
        Storage.write(p, d, page, index, dest.copyWithCount(dest.getCount() + n));
        carried.shrink(n);
        p.getInventory().setChanged();
        p.containerMenu.broadcastFullState();
        sync(p, d);
    }

    static class Plan {
        final List<ItemStack> stacks = new ArrayList<>();
        final List<Consumer<ItemStack>> writers = new ArrayList<>();
        final List<Integer> rules = new ArrayList<>();
        final List<Integer> factors = new ArrayList<>();
        boolean valid = true;

        void add(ItemStack s, int rule, int factor, Consumer<ItemStack> write) {
            this.factors.add(factor);
            if (s.getCount() > Storage.cap(s, factor)) this.valid = false;
            this.stacks.add(s.isEmpty() ? null : s.copy());
            this.rules.add(rule);
            this.writers.add(write);
        }

        void commit(List<ItemStack> result) {
            for (int i = 0; i < result.size(); i++) {
                this.writers.get(i).accept(result.get(i) == null ? ItemStack.EMPTY : result.get(i));
            }
        }

        List<ItemStack> sorted(int mode) {
            Comparator<ItemStack> id = Comparator.comparing(s -> {
                ResourceLocation k = ForgeRegistries.ITEMS.getKey(s.getItem());
                return k == null ? "" : k.toString();
            });
            Comparator<ItemStack> order = switch (mode) {
                case 1 -> id;
                case 2 -> Comparator.comparingInt(ItemStack::getCount).reversed().thenComparing(id);
                default -> Comparator.comparingInt(Organize::group).thenComparing(id);
            };
            return Organize.pack.sort(
                this.stacks, order,
                this.rules.stream().mapToInt(Integer::intValue).toArray(),
                this.factors.stream().mapToInt(Integer::intValue).toArray(),
                Organize::group
            );
        }
    }

    static void run(ServerPlayer p, Pages.Action a) {
        AbstractContainerMenu menu = p.containerMenu;
        boolean chest = (menu.getClass() == ChestMenu.class);
        if (menu.containerId != a.check() || (!chest && menu != p.inventoryMenu)
                || !menu.getCarried().isEmpty() || !menu.stillValid(p)) return;

        CompoundTag d = Pages.state(p);
        int active = d.getInt("active");
        int mode = order(d, active);
        int slot = a.slot();
        String op = a.key();

        if (op.equals("sync")) {
            sync(p, d);
            return;
        }
        if (active != a.equipment()) {
            sync(p, d);
            return;
        }

        switch (op) {
            case "lock":
                if (!d.getBoolean("frozen" + active) && slot >= 9 && slot < 36) {
                    int i = Rows.logical(slot, Storage.first(d, active));
                    String key = Rows.lockKey(active, i);
                    d.putInt(key, d.getInt(key) ^ Rows.bit(i));
                }
                break;

            case "freeze":
                d.putBoolean("frozen" + active, mask(d, active) != -1);
                break;

            case "mode":
                if (slot >= 0 && slot < modes.length) d.putInt("mode" + active, slot);
                break;

            case "find":
            case "sort":
            case "all":
            case "box":
            case "put":
            case "take":
            case "refill":
            case "dump": {
                if (!chest && !Set.of("find", "sort", "all").contains(op)) return;
                Plan playerPlan = new Plan();
                Plan boxPlan = new Plan();
                ArrayList<Pages.Hit> hits = new ArrayList<>();

                for (int page = 0; page < Storage.size(d); page++) {
                    if (page == active || op.equals("all") || op.equals("find")) {
                        CompoundTag saved = d.getCompound("p" + page);
                        final int number = page;
                        for (int i = 9; i < Rows.end(Storage.rows(d, page)); i++) {
                            final int index = i;
                            String k = Integer.toString(i);
                            if (op.equals("find") || !lockedAt(d, page, i)) {
                                ItemStack s = Storage.read(p, d, page, i);
                                if (s == null) {
                                    if (op.equals("find")) {
                                        s = Storage.physical(p, d, page, i);
                                    } else {
                                        sync(p, d, "请移开第" + (page + 1) + "页占用储备的物品");
                                        return;
                                    }
                                }
                                if (op.equals("find")) {
                                    if (!s.isEmpty()) {
                                        ResourceLocation key = ForgeRegistries.ITEMS.getKey(s.getItem());
                                        hits.add(new Pages.Hit(
                                            page, i, s.getCount(),
                                            key == null ? "" : key.toString(),
                                            s.getHoverName().getString(),
                                            s.getDescriptionId()
                                        ));
                                    }
                                } else if (Storage.slot(d, page, i) >= 0 || !saved.contains(k) || !s.isEmpty()) {
                                    playerPlan.add(s, priorities(d, page), Storage.factor(d, page),
                                        value -> Storage.write(p, d, number, index, value));
                                }
                            }
                        }
                    }
                }

                if (op.equals("find")) {
                    for (int i = 0; i < Math.max(1, hits.size()); i += 128) {
                        Pages.NET.send(
                            PacketDistributor.PLAYER.with(() -> p),
                            new Pages.Results(hits.subList(i, Math.min(i + 128, hits.size())), i == 0)
                        );
                    }
                    return;
                }

                if (chest && !op.equals("sort") && !op.equals("all")) {
                    ChestMenu cm = (ChestMenu) menu;
                    for (int i = 0; i < cm.getRowCount() * 9; i++) {
                        Slot cell = cm.getSlot(i);
                        if (!cell.mayPickup(p) || cell.getMaxStackSize() != 64 || cell.getClass() != Slot.class) return;
                        boxPlan.add(cell.getItem(), 0, 1, cell::set);
                    }
                }

                if (!playerPlan.valid || !boxPlan.valid) {
                    p.displayClientMessage(Component.literal("存在超量堆叠，已取消操作"), true);
                    return;
                }

                if (op.equals("sort") || op.equals("all")) {
                    List<ItemStack> sorted = playerPlan.sorted(mode);
                    if (sorted == null) {
                        sync(p, d, "容量不足，保留原位置");
                        return;
                    }
                    playerPlan.commit(sorted);
                } else {
                    List<ItemStack> result = boxPlan.stacks;
                    if (op.equals("box")) {
                        result = boxPlan.sorted(mode);
                    } else {
                        boolean deposit = op.equals("put") || op.equals("dump");
                        Plan from = deposit ? playerPlan : boxPlan;
                        Plan to = deposit ? boxPlan : playerPlan;
                        pack.transfer(from.stacks, to.stacks, op.equals("put"), op.equals("refill"),
                            deposit ? 1 : Storage.factor(d, active));
                    }
                    if (result == null) {
                        sync(p, d, "箱子容量不足");
                        return;
                    }
                    for (int i = 0; i < result.size(); i++) {
                        ItemStack stack = result.get(i);
                        Slot cell = menu.getSlot(i);
                        if (stack != null && (!cell.mayPlace(stack)
                                || !cell.container.canPlaceItem(cell.getSlotIndex(), stack)
                                || stack.getCount() > cell.getMaxStackSize(stack))) {
                            p.displayClientMessage(Component.literal("箱子有限制，已取消操作"), true);
                            return;
                        }
                    }
                    boxPlan.commit(result);
                    if (!op.equals("box")) playerPlan.commit(playerPlan.stacks);
                }
                p.getInventory().setChanged();
                menu.broadcastFullState();
                break;
            }

            default:
                return;
        }
        sync(p, d);
    }
}
