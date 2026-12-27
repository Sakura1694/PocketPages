package dev.pages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.StringJoiner;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

final class Organize {

  static final Packing<ItemStack> pack =
      new Packing<>(
          ItemStack::m_150942_,
          ItemStack::m_41613_,
          Storage::base,
          ItemStack::m_41764_,
          ItemStack::m_41777_,
          ItemStack::m_41720_);

  static int order(CompoundTag d, int page) {
    return SortOrder.normalize(
        d.m_128441_("mode" + page) ? d.m_128451_("mode" + page) : d.m_128451_("mode"));
  }

  static int containerOrder(CompoundTag d, int page) {
    return d.m_128441_("boxMode") ? SortOrder.normalize(d.m_128451_("boxMode")) : order(d, page);
  }

  static void saveOrder(CompoundTag d, int page, boolean container, int mode) {
    d.m_128405_(container ? "boxMode" : "mode" + page, SortOrder.normalize(mode));
  }

  static boolean lockedAt(CompoundTag d, int page, int slot) {
    return d.m_128471_("frozen" + page)
        || (d.m_128451_(Rows.lockKey(page, slot)) & Rows.bit(slot)) != 0;
  }

  static int mask(CompoundTag d, int page) {
    if (d.m_128471_("frozen" + page)) {
      return -1;
    } else {
      int mask = 0;
      int first = Storage.first(d, page);

      for (int i = 9; i < 36; i++) {
        if (lockedAt(d, page, Rows.logical(i, first))) {
          mask |= 1 << i - 9;
        }
      }

      return mask;
    }
  }

  static void trimLocks(CompoundTag d, int page, int rows) {
    for (int i = 9; i < Rows.end(20); i += 27) {
      int kept = Math.min(27, 9 + rows * 9 - i);
      String key = Rows.lockKey(page, i);
      if (kept <= 0) {
        d.m_128473_(key);
      } else if (kept < 27 && d.m_128441_(key)) {
        d.m_128405_(key, d.m_128451_(key) & (1 << kept) - 1);
      }
    }
  }

  static boolean locked(int mask, int i) {
    return (mask & 1 << i - 9) != 0;
  }

  static void sync(ServerPlayer p, CompoundTag d) {
    sync(p, d, "");
  }

  static void sync(ServerPlayer p, CompoundTag d, String status) {
    HiddenInventory.changed(p);
    RuleSync.send(p, d);
    Pages.creativeWindow(p);
    int page = d.m_128451_("active");
    Directory names = Layout.directory(d);
    Pages.NET.send(
        PacketDistributor.PLAYER.with(() -> p),
        new Pages.Index(
            page,
            mask(d, page),
            order(d, page),
            priorities(d, page),
            Storage.rows(d, page),
            Storage.first(d, page),
            Operations.clipboard(p),
            names,
            status,
            p.f_36096_.f_38840_,
            BoxGrid.locks(p.f_36096_).toLongArray(),
            Pages.editing(p),
            GroundPickup.auto(p), containerOrder(d, page)));
  }

  static int priorities(CompoundTag d, int page) {
    if (d.m_128441_("layout")) {
      int mask = Layout.range(d, page).m_128451_("groups");
      return d.m_128441_(CategoryRules.KEY) ? mask : Categories.previous(mask);
    } else {
      int legacy =
          d.m_128441_("groups" + page)
              ? d.m_128451_("groups" + page)
              : PageDraft.bit(d.m_128451_("group" + page));
      return Categories.migrate(legacy);
    }
  }

  static String summary(int choices) {
    if (Integer.bitCount(choices) > 3) {
      return "已选 " + Integer.bitCount(choices) + " 类";
    } else {
      StringJoiner selected = new StringJoiner("、");

      for (int i : Pages.categories.names().keySet()) {
        if (PageDraft.matches(choices, i)) {
          selected.add(Pages.categories.name(i));
        }
      }

      return choices == 0 ? "通用" : selected.toString();
    }
  }

  static void settings(ServerPlayer p, Pages.Configure a) {
    if (p != null) {
      CompoundTag d = PageInventory.state(p);
      List<PageDraft.Entry> entries = List.of();
      String error = "";
      if (p.m_6084_()
          && !p.m_5833_()
          && Pages.canNavigate(p, p.f_36096_.f_38840_)
          && p.f_36096_.m_142621_().m_41619_()) {
        if (a.entries().isEmpty() && a.selected() == -1) {
          RuleSync.send(p, d);
          entries = Layout.directory(d);
        } else {
          error = save(p, d, a);
        }
      } else {
        error = "请先放下手上的物品再打开背包";
      }

      Pages.NET.send(
          PacketDistributor.PLAYER.with(() -> p),
          new Pages.ConfigReply(a.request(), d.m_128451_("active"), entries, error));
    }
  }

  private static String save(ServerPlayer p, CompoundTag d, Pages.Configure a) {
    int active = d.m_128451_("active");
    int old = Storage.size(d);
    int count = a.entries().size();
    if (count >= 1
        && a.selected() >= 0
        && a.selected() < count
        && a.entries() instanceof Directory directory) {
      String issue = a.categories().error();
      if (!issue.isEmpty()) return issue;
      int mask = a.categories().mask();
      for (PageDraft.Entry entry : directory.runs.values())
        if ((entry.groups() & ~mask) != 0) return "页面含有已删除的分类";
      SortedSet<Integer> used = Layout.used(d);

      for (int n : used.tailSet(count)) {
        if (Storage.occupied(p, d, n)) {
          return "请先清空第 " + (n + 1) + " 页";
        }
      }

      for (int nx : used.headSet(Math.min(old, count))) {
        String prefix = "第" + (nx + 1) + "页";
        int keep = a.entries().get(nx).rows();
        if (keep < Storage.rows(d, nx)) {
          int row = Storage.occupiedTail(p, d, nx, keep);
          if (row > 0) {
            return "请先清空" + prefix + "第" + row + "行";
          }
        }
      }

      int target = a.selected();
      if (!PageInventory.swap(
          p, d, target, Rows.clamp(Storage.first(d, target), a.entries().get(target).rows())))
        return PageInventory.TOO_LARGE;
      Directory previous = Layout.directory(d);
      Layout.store(d, directory);
      a.categories().store(d);

      for (int nx : used.headSet(Math.min(old, count))) {
        if (previous.get(nx).groups() != directory.get(nx).groups()
            && directory.get(nx).groups() != 0) {
          route(p, d, nx, directory);
        }
      }

      p.m_150109_().m_6596_();
      p.f_36096_.m_38946_();
      sync(p, d, "saved");
      return "";
    } else {
      return "请检查页数、名称和行数";
    }
  }

  static int route(ServerPlayer p, CompoundTag d, int page, Directory pages) {
    if (d.m_128471_("frozen" + page)) {
      return 0;
    } else {
      int remaining = 0;
      int i = 9;

      for (int end = Rows.end(Storage.rows(d, page)); i < end; i++) {
        if (!lockedAt(d, page, i)) {
          ItemStack item = Storage.read(p, d, page, i);
          if (item != null && !item.m_41619_()) {
            int target = PageBindings.target(d, item);
            if (target >= 0) {
              if (target != page) {
                if (item.m_41613_() <= Storage.base(item)
                    && !d.m_128471_("frozen" + target)
                    && Storage.insert(p, d, target, item, true))
                  Storage.write(p, d, page, i, ItemStack.f_41583_);
                else remaining++;
              }
              continue;
            }
            int type = Classifier.type(item, RuleSync.get(p, d));
            int mask = pages.get(page).groups();
            if (item.m_41613_() <= Storage.base(item)
                && Route.move(
                    pages,
                    page,
                    type,
                    to -> !d.m_128471_("frozen" + to) && Storage.insert(p, d, to, item, true))) {
              Storage.write(p, d, page, i, ItemStack.f_41583_);
            } else if (mask != 0 && Categories.rank(mask, type) == 0) {
              remaining++;
            }
          }
        }
      }

      return remaining;
    }
  }

  static void run(ServerPlayer p, Pages.Action a) {
    AbstractContainerMenu menu = p.f_36096_;
    BoxGrid storage = BoxGrid.of(menu, p);
    boolean chest = storage != null;
    if (Pages.canNavigate(p, a.check()) && menu.m_142621_().m_41619_()) {
      CompoundTag d = PageInventory.state(p);
      int active = d.m_128451_("active");
      int mode = a.key().equals("box") ? containerOrder(d, active) : order(d, active);
      int slot = a.slot();
      String op = a.key();
      if (op.equals("sync")) {
        sync(p, d);
      } else if (active != a.equipment()) {
        sync(p, d);
      } else {
        if (op.equals("mode") || op.equals("boxMode")) {
          boolean boxMode = op.equals("boxMode");
          if (!SortOrder.valid(slot) || boxMode && !chest) {
            return;
          }

          mode = slot;
          saveOrder(d, active, boxMode, slot);
          op = boxMode ? "box" : "sort";
        }

        if (!op.equals("take") && !op.equals("quick")) {
          String notice = "";
          switch (op) {
            case "lock":
            case "lockCell":
              int i =
                  op.equals("lockCell")
                      ? slot
                      : (slot >= 9 && slot < 36
                          ? Rows.logical(slot, Storage.first(d, active))
                          : -1);
              if (!d.m_128471_("frozen" + active)
                  && i >= 9
                  && i < Rows.end(Storage.rows(d, active))) {
                String key = Rows.lockKey(active, i);
                d.m_128405_(key, d.m_128451_(key) ^ Rows.bit(i));
              }
              break;
            case "lockBox":
              if (storage != null && storage.slot(slot) != null) {
                BoxGrid.locks(menu).flip(slot - 256);
              }
              break;
            case "freeze":
              d.m_128379_("frozen" + active, mask(d, active) != -1);
              break;
            case "find":
            case "sort":
            case "all":
            case "box":
            case "put":
            case "refill":
            case "dump":
              if (!chest && !Set.of("find", "sort", "all").contains(op)) {
                sync(p, d, "无法识别可写储物区");
                return;
              }

              if (op.equals("sort")) {
                Directory dir = Layout.directory(d);
                if (d.m_128441_(PageBindings.KEY)
                    || dir.runs.values().stream().anyMatch(e -> e.groups() != 0)) {
                  int remaining = route(p, d, active, dir);
                  if (remaining > 0) {
                    notice = "没有合适的空位，保留 " + remaining + " 组";
                  }
                }
              }

              Organize.Plan player = new Organize.Plan();
              Organize.Plan box = new Organize.Plan();
              if (op.equals("all")) player.allPages(d);
              ArrayList<Pages.Hit> hits = new ArrayList<>();

              for (int page :
                  op.equals("box")
                      ? List.<Integer>of()
                      : (!op.equals("all") && !op.equals("find")
                          ? List.of(active)
                          : Layout.candidates(d, op.equals("all")))) {
                if (page == active || op.equals("all") || op.equals("find")) {
                  CompoundTag saved = d.m_128469_("p" + page);
                  int number = page;
                  int end = Rows.end(Storage.rows(d, page));
                  int rule = priorities(d, page);
                  if (op.equals("find") || !d.m_128471_("frozen" + page)) {
                    int layout = op.equals("all") ? order(d, page) : op.equals("sort") ? mode : 0;
                    GroupGrid grid =
                        !op.equals("sort") && !op.equals("all")
                            ? null
                            : player.grid((end - 9) / 9, layout);

                    for (int offset = 0; offset < end - 9; offset++) {
                      int ix = 9 + SortOrder.cell(offset, (end - 9) / 9, layout);
                      String k = ix + "";
                      if (op.equals("find") || !lockedAt(d, page, ix)) {
                        ItemStack s = Storage.read(p, d, page, ix);

                        if (op.equals("find")) {
                          if (!s.m_41619_()) {
                            hits.add(
                                new Pages.Hit(
                                    page,
                                    ix,
                                    Integer.toString(s.m_41613_()),
                                    ForgeRegistries.ITEMS.getKey(s.m_41720_()).toString(),
                                    s.m_41786_().m_6881_().getString(),
                                    s.m_41778_()));
                          }
                        } else if ((Storage.slot(d, page, ix) >= 0
                                || !saved.m_128441_(k)
                                || !s.m_41619_())
                            && s.m_41613_() <= Storage.base(s)) {
                          if (grid != null) {
                            grid.include(offset);
                          }

                          if (player.bindings != null) player.pages.add(page);
                          player.add(s, rule, value -> Storage.write(p, d, number, ix, value));
                        }
                      }
                    }
                  }
                }
              }

              if (op.equals("find")) {
                if (chest) {
                  for (Slot cell : storage.cells()) {
                    if (cell.m_6657_()) {
                      ItemStack item = cell.m_7993_();
                      hits.add(
                          new Pages.Hit(
                              -2,
                              BoxGrid.address(cell),
                              item.m_41613_() + "",
                              ForgeRegistries.ITEMS.getKey(item.m_41720_()).toString(),
                              item.m_41786_().getString(),
                              item.m_41778_()));
                    }
                  }
                }

                for (int ix = 0; ix < Math.max(1, hits.size()); ix += 128) {
                  Pages.NET.send(
                      PacketDistributor.PLAYER.with(() -> p),
                      new Pages.Results(
                          hits.subList(ix, Math.min(ix + 128, hits.size())), ix == 0));
                }

                return;
              }

              ArrayList<Slot> targets = new ArrayList<>();
              if (chest && !op.equals("sort") && !op.equals("all")) {
                int orientation = op.equals("box") ? mode : 0;
                GroupGrid grid = box.grid(storage.rows(), storage.width(), orientation);

                for (int ix = 0; ix < storage.layout().size(); ix++) {
                  Slot cellx =
                      storage
                          .layout()
                          .get(SortOrder.cell(ix, storage.rows(), storage.width(), orientation));
                  if (cellx != null
                      && !BoxGrid.locked(p, BoxGrid.address(cellx))
                      && !StorageBridge.restricted(cellx)
                      && BoxGrid.writable(cellx, p)) {
                    grid.include(ix);
                    targets.add(cellx);
                    box.add(
                        cellx.m_7993_(),
                        0,
                        stackx -> {
                          if (!ItemStack.m_41728_(cellx.m_7993_(), stackx)) {
                            cellx.m_5852_(stackx);
                          }
                        });
                  }
                }
              }

              if (!op.equals("sort") && !op.equals("all") && targets.isEmpty()) {
                sync(p, d, "没有可整理的储物格");
                return;
              }

              if (!player.valid || !box.valid) {
                p.m_5661_(Component.m_237113_("存在超量堆叠，已取消操作"), true);
                return;
              }

              if (!op.equals("sort") && !op.equals("all")) {
                List<ItemStack> result = box.stacks;
                if (op.equals("box")) {
                  result = box.sorted(mode, RuleSync.get(p, d));
                  notice = "已整理容器 · " + SortOrder.label(mode);
                } else {
                  boolean deposit = op.equals("put") || op.equals("dump");
                  Organize.Plan from = deposit ? player : box;
                  Organize.Plan to = deposit ? box : player;
                  int before =
                      from.stacks.stream()
                          .filter(Objects::nonNull)
                          .mapToInt(ItemStack::m_41613_)
                          .sum();
                  pack.transfer(from.stacks, to.stacks, op.equals("put"), op.equals("refill"));
                  int moved =
                      before
                          - from.stacks.stream()
                              .filter(Objects::nonNull)
                              .mapToInt(ItemStack::m_41613_)
                              .sum();
                  if (moved == 0) {
                    sync(
                        p,
                        d,
                        op.equals("put")
                            ? "没有可存入的同类物品"
                            : (op.equals("refill") ? "没有可补满的同类堆叠" : "无可存物品或容器已满"));
                    return;
                  }

                  notice = (deposit ? "已存入 " : "已补充 ") + moved + " 个物品";
                }

                if (result == null) {
                  sync(p, d, "箱子容量不足");
                  return;
                }

                for (int ixx = 0; ixx < result.size(); ixx++) {
                  ItemStack stack = result.get(ixx);
                  if (!BoxGrid.accepts(targets.get(ixx), stack)) {
                    p.m_5661_(Component.m_237113_("箱子有限制，已取消操作"), true);
                    return;
                  }
                }

                try {
                  if (!BoxGrid.commit(targets, result)) {
                    menu.m_182423_();
                    sync(p, d, "容器拒绝写入，已恢复原位");
                    return;
                  }
                } catch (RuntimeException var31) {
                  menu.m_182423_();
                  sync(p, d, "容器恢复失败，请立即核对物品");
                  return;
                }

                if (!op.equals("box")) {
                  player.commit(player.stacks);
                }
              } else {
                List<ItemStack> sorted = player.sorted(mode, RuleSync.get(p, d));
                if (sorted == null) {
                  sync(p, d, "可用格不足或白名单不匹配，保留原位置");
                  return;
                }

                player.commit(sorted);
              }

              p.m_150109_().m_6596_();
              menu.m_182423_();
              break;
            default:
              return;
          }

          sync(p, d, notice);
        } else if (storage == null) {
          sync(p, d, "没有可读取的储物区");
        } else {
          Slot source = op.equals("quick") ? storage.slot(slot) : null;
          if (!op.equals("quick")
              || source != null
                  && source.m_6657_()
                  && Pages.fingerprint(source.m_7993_()) == a.source()) {
            String resultx = Receive.take(p, d, source == null ? storage.cells() : List.of(source));
            sync(p, d, resultx);
          } else {
            sync(p, d, "格子已变化，请重新取出");
          }
        }
      }
    }
  }

  static class Plan {
    final List<ItemStack> stacks = new ArrayList<>();
    final List<Consumer<ItemStack>> writers = new ArrayList<>();
    final List<Integer> rules = new ArrayList<>();
    CompoundTag bindings;
    final List<Integer> pages = new ArrayList<>();
    final List<GroupGrid> grids = new ArrayList<>();
    boolean valid = true;
    private boolean all;
    private boolean filtered;

    void allPages(CompoundTag d) {
      all = true;
      filtered = d.m_128431_().stream().anyMatch(k -> k.startsWith("allow") && d.m_128425_(k, 9));
      if (filtered || d.m_128441_(PageBindings.KEY)) bindings = d;
    }

    GroupGrid grid(int rows, int mode) {
      return this.grid(rows, 9, mode);
    }

    GroupGrid grid(int rows, int width, int mode) {
      GroupGrid grid = new GroupGrid(this.stacks.size(), rows, width, mode);
      this.grids.add(grid);
      return grid;
    }

    void add(ItemStack s, int rule, Consumer<ItemStack> write) {
      if (s.m_41613_() > Storage.base(s)) {
        this.valid = false;
      }

      this.stacks.add(s.m_41619_() ? null : s.m_41777_());
      this.rules.add(rule);
      this.writers.add(write);
    }

    void commit(List<ItemStack> result) {
      for (int i = 0; i < result.size(); i++) {
        this.writers.get(i).accept(result.get(i) == null ? ItemStack.f_41583_ : result.get(i));
      }
    }

    private static Comparator<ItemStack> comparator(int mode, CategoryRules categories) {
      Comparator<ItemStack> id =
          Comparator.comparing(s -> ForgeRegistries.ITEMS.getKey(s.m_41720_()).toString());

      return switch (SortOrder.key(mode)) {
            case 1 -> id;
            case 2 -> Comparator.comparingInt(ItemStack::m_41613_).reversed().thenComparing(id);
            case 3 ->
                Comparator.<ItemStack>comparingDouble(
                        s ->
                            SortOrder.remaining(
                                s.m_41773_(),
                                s.m_41776_(),
                                s.m_41782_() && s.m_41783_().m_128471_("Unbreakable")))
                    .reversed()
                    .thenComparing(id);
            case 4 ->
                Comparator.<ItemStack>comparingInt(s -> s.m_41791_().ordinal())
                    .reversed()
                    .thenComparing(id);
            default ->
                Comparator.<ItemStack>comparingInt(stack -> Classifier.type(stack, categories))
                    .thenComparing(id);
          };
    }

    List<ItemStack> sorted(int mode, CategoryRules categories) {
      // Routing must not depend on the page that happened to launch "all".
      Comparator<ItemStack> order = comparator(all ? 0 : mode, categories);
      int[] masks = rules.stream().mapToInt(Integer::intValue).toArray();
      List<ItemStack> result =
          bindings == null
              ? Organize.pack.sort(
                  stacks, order, masks, stack -> Classifier.type(stack, categories))
              : BoundSort.sort(bindings, pages, stacks, masks, order, categories, filtered);
      if (result != null) {
        for (GroupGrid grid : this.grids) {
          if (all) grid.order(result, comparator(grid.mode, categories));
          grid.arrange(result, ItemStack::m_41656_);
        }
      }

      return result;
    }
  }
}
