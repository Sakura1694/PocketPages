package dev.pages;

import java.util.BitSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.Builder;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig.Type;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

@Mod("pocketpages")
public class Pages {
  static int SIZE = 5;
  static int rows = 3;
  static int firstRow;
  static Directory labels = new Directory(5);
  static int revision;
  static int indexVersion;
  static int clipboard;
  static boolean cheats, autoPickup;
  static final Pages.Preview[] selectionRows = new Pages.Preview[20];
  static final Pages.Preview[] preview = new Pages.Preview[20];
  static String notice = "";
  static int shown;
  static int locks;
  static int mode, boxMode;
  static int rule;
  static int boxId;
  static BitSet boxLocks = new BitSet();
  static List<Pages.Hit> hits = List.of();
  static final SimpleChannel NET =
      NetworkRegistry.newSimpleChannel(
          new ResourceLocation("pocketpages", "main"), () -> "32", "32"::equals, "32"::equals);
  static Pages.Receipt receipt;
  static EditSession.Reply lastReply;
  static Pages.ConfigReply configReply;
  static CategoryRules categories = CategoryRules.DEFAULT;
  static final BooleanValue SKIP_DELETE;
  static final ConfigValue<List<? extends String>> PINNED_EFFECTS;
  static final ForgeConfigSpec CLIENT_CONFIG;
  static final ConfigValue<List<? extends Integer>> BAR_TOOLS;
  static final ForgeConfigSpec.IntValue BAR_SIZE;
  static final BooleanValue LOCK_UI, CLASSIC, ABOVE, MINI, BAG_WHEEL, SWIPES;
  static final ConfigValue<List<? extends String>> POSITIONS, QUIET;

  static String pageName(int page) {
    String name = page >= 0 && page < labels.size() ? labels.get(page).name() : "";
    return name.isEmpty() ? "第" + (page + 1) + "页" : name;
  }

  static void detail(ServerPlayer p, int cell, int token) {
    CompoundTag data = PageInventory.state(p);
    int page = data.m_128451_("active");
    if (cell >= 9 && cell < Rows.end(Storage.rows(data, page))) {
      ItemStack stack = Storage.read(p, data, page, cell);
      if (stack != null) {
        NET.send(
            PacketDistributor.PLAYER.with(() -> p),
            new Pages.Detail(
                p.f_36096_.f_38840_,
                page,
                cell,
                token,
                stack.m_255036_(Math.min(stack.m_41613_(), 64)),
                Integer.toString(stack.m_41613_())));
      }
    }
  }

  static void creativeWindow(ServerPlayer p) {
    if (p.m_7500_() && p.f_36096_ == p.f_36095_) {
      ItemStack[] cells = new ItemStack[27];

      for (int i = 0; i < 27; i++) {
        cells[i] = p.m_150109_().m_8020_(9 + i).m_41777_();
      }

      NET.send(PacketDistributor.PLAYER.with(() -> p), new Pages.CreativeWindow(cells));
    }
  }

  public Pages() {
    ModLoadingContext.get().registerConfig(Type.CLIENT, CLIENT_CONFIG);
    PageNetwork.register();
    MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, HiddenInventory::query);
    MinecraftForge.EVENT_BUS.addListener(HiddenInventory::tick);
    MinecraftForge.EVENT_BUS.addListener(Overflow::tick);
    MinecraftForge.EVENT_BUS.addListener(Classifier::reload);
    MinecraftForge.EVENT_BUS.addListener(PageInventory::logout);
    MinecraftForge.EVENT_BUS.addListener(ManualMoves::closed);
    MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, PageInventory::death);
    MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, GroundPickup::observe);
    MinecraftForge.EVENT_BUS.addListener(LegacyMigration::login);
    MinecraftForge.EVENT_BUS.addListener(Worn::tick);
    MinecraftForge.EVENT_BUS.addListener(PersistentBuffs::respawn);
    MinecraftForge.EVENT_BUS.addListener(PersistentBuffs::login);
    MinecraftForge.EVENT_BUS.addListener(PersistentBuffs::changed);
    MinecraftForge.EVENT_BUS.addListener(PersistentBuffs::tick);
    MinecraftForge.EVENT_BUS.addListener(ConsumableEffects::finish);
    MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, EndlessFood::beforeFinish);
    MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EndlessFood::onDrop);
    MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, EndlessFood::finish);
    MinecraftForge.EVENT_BUS.addListener(RecoveryCommand::register);
  }

  static int fingerprint(ItemStack s) {
    return Objects.hash(s.m_41720_().toString(), s.m_41613_(), s.m_41783_());
  }

  static boolean canNavigate(ServerPlayer p, double container) {
    AbstractContainerMenu menu = p.f_36096_;
    return menu.f_38840_ == container
        && (menu == p.f_36095_ || menu.m_6875_(p) && PlayerSlots.present(menu, p));
  }

  static boolean editing(Player p) {
    return !p.getPersistentData().m_128469_("PlayerPersisted").m_128471_("PocketPagesEditingOff");
  }

  static void handle(ServerPlayer p, Pages.Action a) {
    if (p != null && PacketLimiter.allow(p.m_20148_())) {
      if (a.op.equals("pickupMode")) {
        if (p.m_6084_()
            && !p.m_5833_()
            && canNavigate(p, a.menuId)
            && (a.slot == 0 || a.slot == 1)) {
          CompoundTag d = PageInventory.state(p);
          GroundPickup.configure(p, a.slot == 1);
          Organize.sync(p, d, a.slot == 1 ? "拾取时按分类分配" : "拾取时优先当前页");
        }
      } else if (a.op.equals("editing")) {
        if (p.m_6084_()
            && !p.m_5833_()
            && canNavigate(p, a.menuId)
            && p.f_36096_.m_142621_().m_41619_()) {
          CompoundTag d = PageInventory.state(p);
          p.getPersistentData()
              .m_128469_("PlayerPersisted")
              .m_128379_("PocketPagesEditingOff", a.slot != 1);
          Undo.clear(p);
          Operations.clear(p);
          Organize.sync(p, d, editing(p) ? "已开启个人作弊" : "已关闭个人作弊");
        }
      } else if (a.op.equals("manage") && a.key.equals("undo")) {
        Undo.restore(p, a.check);
      } else {

        boolean track =
            switch (a.op) {
              case "page", "row", "preview", "inspect" -> false;
              case "manage" -> !a.key.equals("sync") && !a.key.equals("find");
              default -> true;
            };

        try (Undo undo = Undo.start(p, track)) {
          perform(p, a);
        }
      }
    }
  }

  static void perform(ServerPlayer p, Pages.Action a) {
    if (a.token != 0) {
      String issue = p.m_6084_() && !p.m_5833_() ? ServerItemEditor.applyEdit(p, a) : "当前无法修改物品";
      boolean ok = issue.isEmpty();
      if (ok && a.slot >= 64 && a.slot < 256) {
        detail(p, a.slot - 64, a.token);
      }

      int fingerprint = ok ? fingerprint(ServerItemEditor.editStack(p, a.slot)) : 0;
      NET.send(
          PacketDistributor.PLAYER.with(() -> p),
          new EditSession.Reply(a.token, ok, fingerprint, issue));
    } else if (p.m_6084_() && !p.m_5833_()) {
      if (a.op.equals("manage")) {
        Organize.run(p, a);
      } else {
        boolean navigation = a.op.equals("page") || a.op.equals("row") || a.op.equals("preview");
        if (!navigation || canNavigate(p, a.value)) {
          CompoundTag data = PageInventory.state(p);
          if (a.op.equals("inspect")) {
            if (canNavigate(p, a.value)
                && data.m_128451_("active") == a.equipment
                && p.f_36096_.m_142621_().m_41619_()) {
              detail(p, a.slot, a.check);
            }
          } else if (a.op.equals("preview")) {
            int page = data.m_128451_("active");
            if (page == a.equipment) {
              for (int row = 0; row < Storage.rows(data, page); row++) {
                if (a.key.equals("select")
                    || Rows.physical(9 + row * 9, Storage.first(data, page)) < 0) {
                  ItemStack[] items = new ItemStack[9];
                  String[] counts = new String[9];
                  int[] checks = new int[9];
                  int locked = 0;

                  for (int i = 0; i < 9; i++) {
                    int index = 9 + row * 9 + i;
                    ItemStack stack = Storage.read(p, data, page, index);
                    checks[i] = fingerprint(stack);

                    counts[i] = Integer.toString(stack.m_41613_());
                    items[i] = stack.m_255036_(Math.min(64, stack.m_41613_()));
                    if (Organize.lockedAt(data, page, index)) {
                      locked |= 1 << i;
                    }
                  }

                  NET.send(
                      PacketDistributor.PLAYER.with(() -> p),
                      new Pages.Preview(page, a.slot, row, items, counts, locked, checks));
                }
              }
            }
          } else if (!a.op.equals("page") && !a.op.equals("row")) {
            String issue = ServerItemEditor.applyEdit(p, a);
            if (!issue.isEmpty()) {
              p.m_5661_(Component.m_237113_(issue), true);
            }
          } else {
            int current = data.m_128451_("active");
            boolean scroll = a.op.equals("row");
            int next = scroll ? current : a.slot;
            if (next >= 0 && next < Storage.size(data) && (!scroll || current == a.equipment)) {
              int height = Storage.rows(data, next);
              int to =
                  scroll
                      ? Rows.clamp(a.slot, height)
                      : (a.key.equals("find")
                          ? Rows.center(a.check, height)
                          : Storage.first(data, next));
              if (next != current || to != Storage.first(data, current)) {
                if (!PageInventory.swap(p, data, next, to)) {
                  Organize.sync(p, data, PageInventory.TOO_LARGE);
                  return;
                }
                p.m_150109_().m_6596_();
                p.f_36096_.m_38946_();
              }
            }

            Organize.sync(p, data, "page");
          }
        }
      }
    }
  }

  static {
    Builder builder = new Builder();
    SKIP_DELETE =
        builder
            .comment("Skip confirmation when deleting an entire stack.")
            .define("skipDeleteConfirmation", false);
    PINNED_EFFECTS =
        builder
            .comment("Pinned effect registry IDs, newest first.")
            .defineListAllowEmpty(
                List.of("pinnedEffects"),
                List.of(),
                v -> v instanceof String id && ResourceLocation.m_135820_(id) != null);
    BAR_TOOLS =
        builder.defineListAllowEmpty(
            List.of("toolbarActions"),
            StripLayout.DEFAULT,
            v -> v instanceof Integer i && StripLayout.AVAILABLE.contains(i));
    BAR_SIZE = builder.defineInRange("toolbarSize", 0, 0, 24);
    CLASSIC = builder.define("classicToolbar", false);
    ABOVE = builder.define("preferAbove", false);
    MINI = builder.define("collapseToolbar", false);
    BAG_WHEEL = builder.define("scrollOverInventory", false);
    SWIPES = builder.define("shiftDragAcrossContainers", true);
    LOCK_UI = builder.define("lockInterface", false);
    QUIET =
        builder.defineListAllowEmpty(List.of("hiddenMenus"), List.of(), v -> v instanceof String);
    POSITIONS =
        builder.defineListAllowEmpty(List.of("positions"), List.of(), v -> v instanceof String);
    CLIENT_CONFIG = builder.build();
  }

  record Action(
      String op,
      int slot,
      int check,
      String key,
      double value,
      int equipment,
      int token,
      int menuId,
      int source) {
    Action(
        String op,
        int slot,
        int check,
        String key,
        double value,
        int equipment,
        int token,
        int menuId) {
      this(op, slot, check, key, value, equipment, token, menuId, -1);
    }

    Action(String op, int slot, int check, String key, double value, int equipment, int token) {
      this(op, slot, check, key, value, equipment, token, 0);
    }

    Action(String op, int slot, int check, String key, double value, int equipment) {
      this(op, slot, check, key, value, equipment, 0);
    }
  }

  record ConfigReply(int request, int selected, List<PageDraft.Entry> entries, String error) {}

  record Configure(
      int request, int selected, List<PageDraft.Entry> entries, CategoryRules categories) {}

  record CreativeWindow(ItemStack[] cells) {}

  record Detail(int menu, int page, int cell, int token, ItemStack item, String count) {}

  record Hit(int page, int slot, String count, String id, String name, String translation) {}

  record Index(
      int page,
      int locks,
      int mode,
      int rule,
      int rows,
      int first,
      int clip,
      Directory names,
      String status,
      int box,
      long[] protectedSlots,
      boolean editing,
      boolean autoPickup, int boxMode) {}

  record Move(int token, int container, int source, int first, int slot, int check, int dest) {}

  record Preview(
      int page,
      int serial,
      int row,
      ItemStack[] items,
      String[] counts,
      int locked,
      int[] checks) {}

  record Receipt(int token, String error) {}

  record Results(List<Pages.Hit> items, boolean reset) {}
}
