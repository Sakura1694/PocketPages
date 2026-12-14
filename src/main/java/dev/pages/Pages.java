package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Mod("pocketpages")
public class Pages {
    static int SIZE = 5;
    static int multiplier = 1;
    static int rows = 3;
    static int firstRow = 0;
    static int[] reserve = new int[27];
    static List<String> labels = List.of();
    static int revision;
    static int indexVersion;

    static final Preview[] preview = new Preview[Rows.MAX];
    static String notice = "";
    static int shown;
    static int locks;
    static int mode;
    static int rule;
    static List<Hit> hits = List.of();

    static Receipt receipt;
    static EditSession.Reply lastReply;
    static ConfigReply configReply;

    static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
        new ResourceLocation("pocketpages", "main"),
        () -> "8", "8"::equals, "8"::equals
    );

    static final ForgeConfigSpec.BooleanValue SKIP_DELETE;
    static final ForgeConfigSpec CLIENT_CONFIG;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        SKIP_DELETE = builder.comment("Skip confirmation when destroying an entire stack.")
                             .define("skipDeleteConfirmation", false);
        CLIENT_CONFIG = builder.build();
    }

    static String pageName(int page) {
        String name = (page >= 0 && page < labels.size()) ? labels.get(page) : "";
        return name.isEmpty() ? ("第" + (page + 1) + "页") : name;
    }

    static int extraAt(int slot) {
        return (slot < 9 || slot >= 36) ? 0 : reserve[slot - 9];
    }

    // ==================== Network Packets ====================

    record Preview(int page, int serial, int row, ItemStack[] items, int[] counts, int locked) {}
    record Move(int token, int container, int source, int first, int slot, int check, int extra, int dest) {}
    record Receipt(int token, String error) {}

    record Action(String op, int slot, int check, String key, double value, int equipment, int token) {
        Action(String op, int slot, int check, String key, double value, int equipment) {
            this(op, slot, check, key, value, equipment, 0);
        }
    }

    record Index(int page, int locks, int mode, int rule, int factor, int rows, int first,
                 List<String> names, int[] extra, String status) {}
    record Hit(int page, int slot, int count, String id, String name, String translation) {}
    record Results(List<Hit> items, boolean reset) {}
    record Configure(int request, int selected, List<PageDraft.Entry> entries) {}
    record ConfigReply(int request, int selected, List<PageDraft.Entry> entries, String error) {}

    /** Packet for custom name & multi-line lore editing */
    record RenameLore(int token, int slot, int check, String name, String lore) {}

    /** Packet for pasting an item stack from client clipboard into a slot */
    record PasteItem(int token, int slot, int check, ItemStack template, int count) {}

    static void encodePages(FriendlyByteBuf b, List<PageDraft.Entry> entries) {
        b.writeCollection(entries, (buf, v) -> {
            buf.writeUtf(v.name(), 24);
            buf.writeInt(v.groups());
            buf.writeByte(v.factor());
            buf.writeByte(v.rows());
        });
    }

    static List<PageDraft.Entry> decodePages(FriendlyByteBuf b) {
        int count = b.readVarInt();
        if (count < 0 || count > Limits.MAX_PAGES) throw new IllegalArgumentException("Invalid page count");
        ArrayList<PageDraft.Entry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(new PageDraft.Entry(b.readUtf(24), b.readInt(), b.readUnsignedByte(), b.readUnsignedByte()));
        }
        return list;
    }

    public Pages() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, CLIENT_CONFIG);

        NET.messageBuilder(Action.class, 0, NetworkDirection.PLAY_TO_SERVER)
            .encoder((a, b) -> {
                b.writeUtf(a.op(), 16);
                b.writeInt(a.slot());
                b.writeInt(a.check());
                b.writeUtf(a.key(), 128);
                b.writeDouble(a.value());
                b.writeInt(a.equipment());
                b.writeInt(a.token());
            })
            .decoder(b -> new Action(b.readUtf(16), b.readInt(), b.readInt(), b.readUtf(128), b.readDouble(), b.readInt(), b.readInt()))
            .consumerMainThread((a, c) -> handle(c.get().getSender(), a))
            .add();

        NET.messageBuilder(Index.class, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((a, b) -> {
                b.writeInt(a.page()).writeInt(a.locks()).writeInt(a.mode())
                 .writeInt(a.rule()).writeInt(a.factor())
                 .writeByte(a.rows()).writeByte(a.first());
                b.writeCollection(a.names(), (buf, s) -> buf.writeUtf(s, 24));
                b.writeVarIntArray(a.extra());
                b.writeUtf(a.status(), 128);
            })
            .decoder(b -> new Index(
                b.readInt(), b.readInt(), b.readInt(), b.readInt(), b.readInt(),
                b.readUnsignedByte(), b.readUnsignedByte(),
                b.readList(buf -> buf.readUtf(24)),
                b.readVarIntArray(27),
                b.readUtf(128)
            ))
            .consumerMainThread((a, c) -> {
                indexVersion++;
                shown = a.page();
                locks = a.locks();
                mode = a.mode();
                rule = a.rule();
                multiplier = a.factor();
                rows = a.rows();
                firstRow = a.first();
                labels = a.names();
                SIZE = a.names().size();
                reserve = a.extra();
                if (!a.status().isEmpty()) {
                    notice = a.status();
                    revision++;
                }
            })
            .add();

        NET.messageBuilder(Results.class, 2, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r, b) -> {
                b.writeBoolean(r.reset());
                b.writeCollection(r.items(), (buf, h) -> {
                    buf.writeByte(h.page());
                    buf.writeShort(h.slot());
                    buf.writeVarInt(h.count());
                    buf.writeUtf(h.id(), 128).writeUtf(h.name(), 128).writeUtf(h.translation(), 128);
                });
            })
            .decoder(b -> {
                boolean reset = b.readBoolean();
                List<Hit> items = b.readList(buf -> new Hit(
                    buf.readUnsignedByte(), buf.readUnsignedShort(), buf.readVarInt(),
                    buf.readUtf(128), buf.readUtf(128), buf.readUtf(128)
                ));
                return new Results(items, reset);
            })
            .consumerMainThread((r, c) -> {
                if (r.reset()) hits = new ArrayList<>();
                hits.addAll(r.items());
            })
            .add();

        NET.messageBuilder(EditSession.Reply.class, 3, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r, b) -> b.writeInt(r.token()).writeBoolean(r.accepted()).writeInt(r.fingerprint()))
            .decoder(b -> new EditSession.Reply(b.readInt(), b.readBoolean(), b.readInt()))
            .consumerMainThread((r, c) -> lastReply = r)
            .add();

        NET.messageBuilder(Configure.class, 4, NetworkDirection.PLAY_TO_SERVER)
            .encoder((a, b) -> {
                b.writeInt(a.request()).writeInt(a.selected());
                encodePages(b, a.entries());
            })
            .decoder(b -> new Configure(b.readInt(), b.readInt(), decodePages(b)))
            .consumerMainThread((a, c) -> Organize.settings(c.get().getSender(), a))
            .add();

        NET.messageBuilder(ConfigReply.class, 5, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((a, b) -> {
                b.writeInt(a.request()).writeInt(a.selected());
                encodePages(b, a.entries());
                b.writeUtf(a.error(), 128);
            })
            .decoder(b -> new ConfigReply(b.readInt(), b.readInt(), decodePages(b), b.readUtf(128)))
            .consumerMainThread((r, c) -> configReply = r)
            .add();

        NET.messageBuilder(Preview.class, 6, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r, b) -> {
                b.writeByte(r.page()).writeInt(r.serial()).writeByte(r.row()).writeShort(r.locked());
                for (int i = 0; i < 9; i++) {
                    b.writeItem(r.items()[i]);
                    b.writeVarInt(r.counts()[i]);
                }
            })
            .decoder(b -> {
                int page = b.readUnsignedByte();
                int serial = b.readInt();
                int row = b.readUnsignedByte();
                int locked = b.readUnsignedShort();
                ItemStack[] items = new ItemStack[9];
                int[] counts = new int[9];
                for (int i = 0; i < 9; i++) {
                    items[i] = b.readItem();
                    counts[i] = b.readVarInt();
                }
                return new Preview(page, serial, row, items, counts, locked);
            })
            .consumerMainThread((r, c) -> {
                if (r.row() < preview.length) preview[r.row()] = r;
            })
            .add();

        NET.messageBuilder(Move.class, 7, NetworkDirection.PLAY_TO_SERVER)
            .encoder((a, b) -> b.writeInt(a.token()).writeInt(a.container()).writeInt(a.source())
                                .writeInt(a.first()).writeInt(a.slot()).writeInt(a.check())
                                .writeInt(a.extra()).writeInt(a.dest()))
            .decoder(b -> new Move(b.readInt(), b.readInt(), b.readInt(), b.readInt(),
                                   b.readInt(), b.readInt(), b.readInt(), b.readInt()))
            .consumerMainThread((a, c) -> {
                ServerPlayer p = c.get().getSender();
                if (p == null) return;
                String error = Storage.transfer(p, a);
                NET.send(PacketDistributor.PLAYER.with(() -> p), new Receipt(a.token(), error));
            })
            .add();

        NET.messageBuilder(Receipt.class, 8, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r, b) -> {
                b.writeInt(r.token());
                b.writeUtf(r.error(), 128);
            })
            .decoder(b -> new Receipt(b.readInt(), b.readUtf(128)))
            .consumerMainThread((r, c) -> receipt = r)
            .add();

        NET.messageBuilder(BatchSelect.BatchMove.class, 9, NetworkDirection.PLAY_TO_SERVER)
            .encoder(BatchSelect.BatchMove::encode)
            .decoder(BatchSelect.BatchMove::decode)
            .consumerMainThread((msg, c) -> {
                ServerPlayer p = c.get().getSender();
                if (p == null) return;
                String error = BatchSelect.handleServerBatchMove(p, msg);
                NET.send(PacketDistributor.PLAYER.with(() -> p), new Receipt(msg.token(), error));
            })
            .add();

        NET.messageBuilder(RenameLore.class, 10, NetworkDirection.PLAY_TO_SERVER)
            .encoder((r, b) -> {
                b.writeInt(r.token()).writeInt(r.slot()).writeInt(r.check());
                b.writeUtf(r.name(), 256);
                b.writeUtf(r.lore(), 2048);
            })
            .decoder(b -> new RenameLore(b.readInt(), b.readInt(), b.readInt(), b.readUtf(256), b.readUtf(2048)))
            .consumerMainThread((r, c) -> handleRenameLore(c.get().getSender(), r))
            .add();

        NET.messageBuilder(PasteItem.class, 11, NetworkDirection.PLAY_TO_SERVER)
            .encoder((r, b) -> {
                b.writeInt(r.token()).writeInt(r.slot()).writeInt(r.check());
                b.writeItem(r.template());
                b.writeVarInt(r.count());
            })
            .decoder(b -> new PasteItem(b.readInt(), b.readInt(), b.readInt(), b.readItem(), b.readVarInt()))
            .consumerMainThread((r, c) -> handlePaste(c.get().getSender(), r))
            .add();

        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::death);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, Storage::pickup);
        MinecraftForge.EVENT_BUS.addListener(Storage::refill);
    }

    static CompoundTag state(Player p) {
        CompoundTag root = p.getPersistentData();
        String key = "PlayerPersisted";
        if (!root.contains(key)) root.put(key, new CompoundTag());
        CompoundTag keep = root.getCompound(key);
        if (!keep.contains("pocketpages")) keep.put("pocketpages", new CompoundTag());
        return keep.getCompound("pocketpages");
    }

    static void swap(Player p, CompoundTag data, int next, int nextFirst) {
        int active = data.getInt("active");
        int oldFirst = Storage.first(data, active);
        if (active == next && oldFirst == nextFirst) return;

        Inventory inv = p.getInventory();
        CompoundTag outgoing = data.getCompound("p" + active);
        CompoundTag incoming = (active == next) ? outgoing : data.getCompound("p" + next);

        Rows.move(
            active == next, oldFirst, nextFirst, new ItemStack[27],
            inv::getItem,
            id -> incoming.contains(Integer.toString(id)) ? ItemStack.of(incoming.getCompound(Integer.toString(id))) : ItemStack.EMPTY,
            (id, item) -> {
                if (item.isEmpty()) outgoing.remove(Integer.toString(id));
                else outgoing.put(Integer.toString(id), item.save(new CompoundTag()));
            },
            id -> incoming.remove(Integer.toString(id)),
            inv::setItem
        );
        data.put("p" + active, outgoing);
        data.put("p" + next, incoming);
        data.putInt("first" + next, nextFirst);
        data.putInt("active", next);
    }

    private void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.isSpectator() || p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return;

        CompoundTag data = state(p);
        for (int i = 0; i < Storage.size(data); i++) {
            Storage.drop(p, data, i);
            CompoundTag page = data.getCompound("p" + i);
            for (String k : page.getAllKeys()) {
                ItemStack s = ItemStack.of(page.getCompound(k));
                if (!s.isEmpty() && !EnchantmentHelper.hasVanishingCurse(s)) {
                    p.drop(s, true, false);
                }
            }
            data.remove("p" + i);
            data.remove("first" + i);
        }
        data.putInt("active", 0);
    }

    static int fingerprint(ItemStack s) {
        return Objects.hash(s.getItem().toString(), s.getCount(), s.getTag());
    }

    static boolean canNavigate(ServerPlayer p, double container) {
        AbstractContainerMenu menu = p.containerMenu;
        return menu.containerId == container
            && (menu == p.inventoryMenu || (menu.getClass() == ChestMenu.class && menu.stillValid(p)));
    }

    private static void handleRenameLore(ServerPlayer p, RenameLore r) {
        if (p == null) return;
        boolean ok = false;
        if (p.isAlive() && !p.isSpectator() && p.containerMenu == p.inventoryMenu
                && r.slot() >= 0 && r.slot() < 36 && p.inventoryMenu.getCarried().isEmpty()) {
            ItemStack s = p.getInventory().getItem(r.slot());
            if (!s.isEmpty() && fingerprint(s) == r.check()) {
                CompoundTag d = state(p);
                int page = d.getInt("active");
                if (r.slot() >= 9) {
                    int cell = Rows.logical(r.slot(), Storage.first(d, page));
                    ItemStack logical = Storage.read(p, d, page, cell);
                    if (logical != null && ItemOps.setNameAndLore(logical, r.name(), r.lore())) {
                        Storage.write(p, d, page, cell, logical);
                        Organize.sync(p, d);
                        ok = true;
                    }
                } else {
                    ok = ItemOps.setNameAndLore(s, r.name(), r.lore());
                }
                if (ok) {
                    p.getInventory().setChanged();
                    p.inventoryMenu.broadcastFullState();
                }
            }
        }
        int fp = ok ? fingerprint(p.getInventory().getItem(r.slot())) : 0;
        NET.send(PacketDistributor.PLAYER.with(() -> p), new EditSession.Reply(r.token(), ok, fp));
    }

    private static void handlePaste(ServerPlayer p, PasteItem r) {
        if (p == null) return;
        boolean ok = false;
        if (p.isAlive() && !p.isSpectator() && p.containerMenu == p.inventoryMenu
                && r.slot() >= 0 && r.slot() < 36 && p.inventoryMenu.getCarried().isEmpty()
                && !r.template().isEmpty() && r.count() > 0) {
            ItemStack current = p.getInventory().getItem(r.slot());
            if (fingerprint(current) == r.check()) {
                CompoundTag d = state(p);
                int page = d.getInt("active");
                if (r.slot() >= 9) {
                    int cell = Rows.logical(r.slot(), Storage.first(d, page));
                    int maxCap = Storage.cap(r.template(), Storage.factor(d, page));
                    ItemStack pasted = r.template().copyWithCount(Math.min(r.count(), maxCap));
                    Storage.write(p, d, page, cell, pasted);
                    Organize.sync(p, d);
                } else {
                    int maxCap = r.template().getMaxStackSize();
                    p.getInventory().setItem(r.slot(), r.template().copyWithCount(Math.min(r.count(), maxCap)));
                }
                p.getInventory().setChanged();
                p.inventoryMenu.broadcastFullState();
                ok = true;
            }
        }
        int fp = ok ? fingerprint(p.getInventory().getItem(r.slot())) : 0;
        NET.send(PacketDistributor.PLAYER.with(() -> p), new EditSession.Reply(r.token(), ok, fp));
    }

    static void handle(ServerPlayer p, Action a) {
        if (p == null) return;
        if (a.token() != 0) {
            boolean ok = p.isAlive() && !p.isSpectator() && p.containerMenu == p.inventoryMenu && applyEdit(p, a);
            int fp = ok ? fingerprint(p.getInventory().getItem(a.slot())) : 0;
            NET.send(PacketDistributor.PLAYER.with(() -> p), new EditSession.Reply(a.token(), ok, fp));
            return;
        }
        if (!p.isAlive() || p.isSpectator()) return;
        if (a.op().equals("manage")) {
            Organize.run(p, a);
            return;
        }
        boolean navigation = a.op().equals("page") || a.op().equals("row") || a.op().equals("preview") || a.op().equals("deposit");
        if (navigation ? !canNavigate(p, a.value()) : (p.containerMenu != p.inventoryMenu)) return;

        CompoundTag data = state(p);
        if (a.op().equals("preview")) {
            int page = data.getInt("active");
            if (page != a.equipment()) return;
            for (int row = 0; row < Storage.rows(data, page); row++) {
                if (Rows.physical(9 + row * 9, Storage.first(data, page)) < 0) {
                    ItemStack[] items = new ItemStack[9];
                    int[] counts = new int[9];
                    int locked = 0;
                    for (int i = 0; i < 9; i++) {
                        int index = 9 + row * 9 + i;
                        ItemStack stack = Storage.read(p, data, page, index);
                        if (stack == null) stack = Storage.physical(p, data, page, index);
                        counts[i] = stack.getCount();
                        items[i] = stack.copyWithCount(Math.min(64, counts[i]));
                        if (Organize.lockedAt(data, page, index)) locked |= 1 << i;
                    }
                    NET.send(PacketDistributor.PLAYER.with(() -> p), new Preview(page, a.slot(), row, items, counts, locked));
                }
            }
            return;
        }

        if (a.op().equals("deposit")) {
            if (data.getInt("active") == a.equipment()) Organize.deposit(p, data, a.slot());
            return;
        }

        if (a.op().equals("page") || a.op().equals("row")) {
            int current = data.getInt("active");
            boolean scroll = a.op().equals("row");
            int next = scroll ? current : a.slot();
            if (next >= 0 && next < Storage.size(data) && (!scroll || current == a.equipment())) {
                int height = Storage.rows(data, next);
                int to = scroll
                    ? Rows.clamp(a.slot(), height)
                    : (a.key().equals("find") ? Rows.center(a.check(), height) : Storage.first(data, next));
                if (next != current || to != Storage.first(data, current)) {
                    swap(p, data, next, to);
                    p.getInventory().setChanged();
                    p.containerMenu.broadcastChanges();
                }
            }
            Organize.sync(p, data, "page");
            return;
        }

        if (!applyEdit(p, a)) {
            p.displayClientMessage(Component.literal("未修改，请检查物品、注册名或数值范围"), true);
        }
    }

    private static boolean applyEdit(ServerPlayer p, Action a) {
        if (a.slot() < 0 || a.slot() >= 36 || !p.inventoryMenu.getCarried().isEmpty()) return false;
        ItemStack s = p.getInventory().getItem(a.slot());
        if (s.isEmpty() || fingerprint(s) != a.check() || !Double.isFinite(a.value())) return false;

        CompoundTag d = state(p);
        int page = d.getInt("active");
        if (a.slot() >= 9) {
            int cell = Rows.logical(a.slot(), Storage.first(d, page));
            ItemStack logical = Storage.read(p, d, page, cell);
            if (logical == null) return false;
            logical = logical.copy();
            if (a.op().equals("count")) {
                if (a.value() < 1.0D || a.value() != Math.floor(a.value())
                        || a.value() > Storage.cap(s, Storage.factor(d, page))) return false;
                logical.setCount((int) a.value());
            } else if (!ItemOps.edit(logical, a)) {
                return false;
            }
            Storage.write(p, d, page, cell, logical);
            Organize.sync(p, d);
        } else if (!ItemOps.edit(s, a)) {
            return false;
        }

        p.getInventory().setChanged();
        p.inventoryMenu.broadcastFullState();
        return true;
    }
}
