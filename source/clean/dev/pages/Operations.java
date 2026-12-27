package dev.pages;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;

final class Operations {
  private static final Map<ServerPlayer, Operations.Clip> clips = new WeakHashMap<>();

  // MoveScreen numbers both single and batch requests on the same ordered connection.
  // Undo and clipboard changes must not make a handled request valid again.
  private static final Map<ServerPlayer, Integer> lastToken = new WeakHashMap<>();
  static final String REPLAY = "请求已处理或已过期，请重新操作";

  static boolean acceptToken(ServerPlayer p, int token) {
    Integer last = lastToken.get(p);
    if (last != null && token - last <= 0) return false; // signed distance also handles wrap
    lastToken.put(p, token);
    return true;
  }

  static void logout(ServerPlayer p) {
    clear(p);
    lastToken.remove(p);
  }

  static int clipboard(ServerPlayer p) {
    Operations.Clip c = clips.get(p);
    return c == null ? 0 : c.stacks.size() * (c.cut ? -1 : 1);
  }

  static void clear(ServerPlayer p) {
    clips.remove(p);
  }

  static void register() {
    Pages.NET
        .messageBuilder(Operations.Request.class, 9, NetworkDirection.PLAY_TO_SERVER)
        .encoder(
            (a, b) -> {
              b.writeInt(a.token);
              b.m_130072_(a.op, 12);
              b.writeInt(a.source);
              b.writeInt(a.destination);
              b.m_130089_(a.cells);
              b.m_130089_(a.checks);
              b.writeInt(a.menu);
            })
        .decoder(
            b ->
                new Operations.Request(
                    b.readInt(),
                    b.m_130136_(12),
                    b.readInt(),
                    b.readInt(),
                    b.m_130116_(512),
                    b.m_130116_(512),
                    b.readInt()))
        .consumerMainThread(
            (a, c) -> {
              ServerPlayer p = ((Context) c.get()).getSender();
              if (p != null) {
                // Sweep uses the unnumbered gesture path (token 0).
                if (!a.op.equals("sweep") && !acceptToken(p, a.token)) {
                  Pages.NET.send(PacketDistributor.PLAYER.with(() -> p), new Pages.Receipt(a.token, REPLAY));
                  return;
                }
                String error;
                // Machine and workbench contents are not part of an inventory undo snapshot.
                boolean external =
                    a.op.equals("sweep")
                        && (Workbench.matches(p.f_36096_) || MachineSlots.matches(p.f_36096_));
                try (Undo undo =
                    Undo.start(p, !external && !a.op.equals("copy") && !a.op.equals("cut"))) {
                  error = apply(p, a);
                }

                if (!a.op.equals("sweep"))
                  Pages.NET.send(
                      PacketDistributor.PLAYER.with(() -> p), new Pages.Receipt(a.token, error));
              }
            })
        .add();
  }

  static ItemStack read(ServerPlayer p, CompoundTag d, int page, int cell) {
    return Storage.read(p, d, page, cell);
  }

  static void write(ServerPlayer p, CompoundTag d, int page, int cell, ItemStack s) {
    Storage.write(p, d, page, cell, s);
  }

  static String apply(ServerPlayer p, Operations.Request a) {
    if (p.m_6084_() && !p.m_5833_() && Pages.canNavigate(p, a.menu)) {
      if (!Access.batch(Pages.editing(p), a.op, clipboard(p))) {
        return "请先在配置中开启作弊";
      } else if (!p.f_36096_.m_142621_().m_41619_()) {
        return "请放下光标上的物品";
      } else {
        CompoundTag d = PageInventory.state(p);
        int page = d.m_128451_("active");
        if (page != a.source) {
          return "页面已变化";
        } else {
          BoxGrid grid = BoxGrid.of(p.f_36096_, p);
          if (a.op.equals("sweep")) {
            String notice = Sweep.apply(p, d, grid, a);
            Organize.sync(p, d, notice);
            return "";
          }
          if (a.op.equals("paste")) {
            Operations.Clip clip = clips.get(p);
            if (clip == null) {
              return "剪贴板为空";
            }

            if (a.destination < 0
                || a.destination >= Rows.end(Storage.rows(d, page)) && a.destination < 256) {
              return "目标格无效";
            }

            String error = place(p, d, clip, page, a.destination, grid);
            if (!error.isEmpty()) {
              return error;
            }

            if (clip.cut) {
              clear(p);
            }
          } else {
            int end = Rows.end(Storage.rows(d, page));
            if (!SelectionRules.valid(a.cells, a.checks.length, end, a.op.equals("destroy"))) {
              return "选择无效";
            }

            boolean box = a.cells[0] >= 256;
            ArrayList<ItemStack> items = new ArrayList<>();

            for (int n = 0; n < a.cells.length; n++) {
              int id = a.cells[n];
              if (id < 9 && !PlayerSlots.canTouch(p, id)) {
                return "快捷栏物品正在使用";
              }

              ItemStack stack;
              if (box) {
                Slot slot = grid == null ? null : grid.slot(id);
                if (!BoxGrid.writable(slot, p)) {
                  return "容器格不可用";
                }

                stack = slot.m_7993_();
              } else {
                if (id >= 9 && Organize.lockedAt(d, page, id) && !a.op.equals("copy")) {
                  return "所选格已锁定";
                }

                stack = read(p, d, page, id);
              }

              if (stack == null || stack.m_41619_() || Pages.fingerprint(stack) != a.checks[n]) {
                return "物品已变化，请重新选择";
              }

              if (a.op.equals("repair") && stack.m_41613_() > Storage.base(stack))
                return "请先拆分超过单格上限的物品";
              items.add(stack.m_41777_());
            }

            Operations.Clip clipx =
                new Operations.Clip(
                    !a.op.equals("copy"),
                    box ? -1 : page,
                    a.cells,
                    items,
                    new WeakReference<>(p.f_36096_));
            switch (a.op) {
              case "copy":
              case "cut":
                clips.put(p, clipx);
                break;
              case "destroy":
                for (int idx : a.cells) {
                  if (box) {
                    grid.slot(idx).m_5852_(ItemStack.f_41583_);
                  } else {
                    write(p, d, page, idx, ItemStack.f_41583_);
                  }
                }
                break;
              case "repair":
                int count = 0;

                for (int i = 0; i < items.size(); i++) {
                  ItemStack stackx = items.get(i);
                  if (stackx.m_41776_() > 0 && stackx.m_41773_() > 0) {
                    stackx.m_41721_(0);
                    count++;
                  }

                  if (box && !BoxGrid.accepts(grid.slot(a.cells[i]), stackx)) {
                    return "容器有存入限制";
                  }
                }

                if (count == 0) {
                  return "没有需要修复的物品";
                }

                for (int i = 0; i < items.size(); i++) {
                  if (box) {
                    Slot slot = grid.slot(a.cells[i]);
                    if (!ItemStack.m_41728_(slot.m_7993_(), items.get(i))) {
                      slot.m_5852_(items.get(i));
                    }
                  } else if (!ItemStack.m_41728_(items.get(i), read(p, d, page, a.cells[i]))) {
                    Storage.write(p, d, page, a.cells[i], items.get(i));
                  }
                }
                break;
              case "collect":
                if (box && grid != null) {
                  String notice =
                      Receive.take(p, d, Arrays.stream(a.cells).mapToObj(grid::slot).toList());
                  Organize.sync(p, d, notice);
                  return notice.startsWith("已取出") ? "" : notice;
                }

                return "请选择容器物品";
              case "move":
              case "store":
                boolean store = a.op.equals("store");
                if (store
                    ? box || grid == null
                    : !box && a.destination == page
                        || a.destination < 0
                        || a.destination >= Storage.size(d)) {
                  return "目标无效";
                }

                String errorx = place(p, d, clipx, a.destination, store ? -2 : -1, grid);
                if (!errorx.isEmpty()) {
                  return errorx;
                }
                break;
              default:
                return "无效操作";
            }
          }

          if (!a.op.equals("copy") && !a.op.equals("cut")) {
            p.m_150109_().m_6596_();
            p.f_36096_.m_38946_();
          }

          Organize.sync(p, d);
          return "";
        }
      }
    } else {
      return "容器已变化";
    }
  }

  static String place(
      ServerPlayer p, CompoundTag d, Operations.Clip clip, int dest, int at, BoxGrid grid) {
    boolean intoBox = at == -2 || at >= 256;
    BitSet excluded = new BitSet();
    if (clip.cut) {
      if (clip.box()) {
        if (grid == null || clip.origin.get() != p.f_36096_) {
          return "剪切来源容器已关闭";
        }

        for (int i = 0; i < clip.cells.length; i++) {
          Slot slot = grid.slot(clip.cells[i]);
          if (!BoxGrid.writable(slot, p)
              || !ItemStack.m_41728_(slot.m_7993_(), clip.stacks.get(i))) {
            return "容器物品已变化";
          }

          if (intoBox) {
            excluded.set(clip.cells[i]);
          }
        }
      } else {
        if (clip.page >= Storage.size(d)) {
          return "来源页已移除";
        }

        int i = 0;

        while (i < clip.cells.length) {
          int id = clip.cells[i];
          if (id < 9 && !PlayerSlots.canTouch(p, id)) {
            return "快捷栏来源正在使用";
          }

          if (id < Rows.end(Storage.rows(d, clip.page))
              && (id < 9 || !Organize.lockedAt(d, clip.page, id))) {
            ItemStack live = read(p, d, clip.page, id);
            if (live != null && ItemStack.m_41728_(live, clip.stacks.get(i))) {
              // Storage.write cannot restore an over-cap source if a later slot refuses the move.
              if (live.m_41613_() > Storage.base(live)) return "请先拆分超过单格上限的物品";
              if (!intoBox && (clip.page == dest || id < 9)) {
                excluded.set(id);
              }

              i++;
              continue;
            }

            return "剪切来源已变";
          }

          return "来源格不可用";
        }
      }
    }

    String result =
        intoBox ? intoBox(p, d, clip, grid, at, excluded) : intoPage(p, d, clip, dest, at, excluded, grid);
    if (result.isEmpty()
        && clip.cut
        && !clip.box()
        && !intoBox
        && (at < 0 || at >= 9)
        && clip.page != dest) {
      List<ItemStack> direct = new ArrayList<>();
      for (int i = 0; i < clip.cells.length; i++)
        if (clip.cells[i] >= 9) direct.add(clip.stacks.get(i));
      if (!direct.isEmpty()) PageBindings.offer(p, d, dest, direct);
    }
    return result;
  }

  static String intoBox(
      ServerPlayer p, CompoundTag d, Operations.Clip clip, BoxGrid grid, int at, BitSet excluded) {
    if (grid == null) {
      return "容器已关闭";
    } else {
      ArrayList<Slot> cells = new ArrayList<>();
      ArrayList<ItemStack> target = new ArrayList<>();
      int preferred = -1;

      for (Slot s : grid.cells()) {
        if (!excluded.get(BoxGrid.address(s)) && BoxGrid.writable(s, p)) {
          if (BoxGrid.address(s) == at) {
            preferred = cells.size();
          }

          cells.add(s);
          target.add(s.m_6657_() ? s.m_7993_() : null);
        }
      }

      if (at >= 0 && preferred < 0) {
        return "请选择其他容器格";
      } else {
        List<ItemStack> plan = Organize.pack.batch(clip.stacks, target, preferred);
        if (plan == null) {
          return "容器空间不足，未移动";
        } else {
          for (int ix = 0; ix < plan.size(); ix++) {
            if (!BoxGrid.accepts(cells.get(ix), plan.get(ix))) {
              return "容器有存入限制";
            }
          }

          return commitMove(p, d, clip, grid, cells.stream().map(s -> new Cell(-1, -1, s)).toList(), plan);
        }
      }
    }
  }

  static String intoPage(
      ServerPlayer p, CompoundTag d, Operations.Clip clip, int dest, int at, BitSet excluded, BoxGrid grid) {
    if (at >= 0 && excluded.get(at)) {
      return "请选择其他格子";
    } else {
      boolean hot = at >= 0 && at < 9;
      if (!hot && clip.stacks.stream().anyMatch(s -> !PageFilter.allows(d, dest, s)))
        return "目标页白名单不允许部分物品";
      if (hot && !PlayerSlots.canTouch(p, at)) {
        return "快捷栏目标正在使用";
      } else if (!hot && d.m_128471_("frozen" + dest)) {
        return "目标页已锁定";
      } else {
        List<ItemStack> target = new ArrayList<>();
        List<Integer> cells = new ArrayList<>();
        int preferred = -1;

        for (int id = hot ? at : 9; id < (hot ? at + 1 : Rows.end(Storage.rows(d, dest))); id++) {
          if (!excluded.get(id) && (hot || !Organize.lockedAt(d, dest, id))) {
            ItemStack s = read(p, d, dest, id);
            if (s != null
                && (hot
                    || !s.m_41619_()
                    || Storage.slot(d, dest, id) >= 0
                    || !d.m_128469_("p" + dest).m_128441_(id + ""))
                && s.m_41613_() <= Storage.base(s)) {
              if (id == at) {
                preferred = cells.size();
              }

              target.add(s.m_41619_() ? null : s);
              cells.add(id);
            }
          }
        }

        if (at >= 0 && preferred < 0) {
          return "目标格不可用";
        } else {
          List<ItemStack> plan = Organize.pack.batch(clip.stacks, target, preferred);
          if (plan == null) {
            return "空间不足，未移动";
          } else {
            return commitMove(p, d, clip, grid, cells.stream().map(i -> new Cell(dest, i, null)).toList(), plan);
          }
        }
      }
    }
  }

  private record Cell(int page, int index, Slot slot) {}

  // A modded slot may pass mayPickup/extract simulation but reject the real empty write.
  // Verify cuts and deposits together, including moves within the same container.
  private static String commitMove(ServerPlayer p, CompoundTag d, Clip clip, BoxGrid grid,
                                   List<Cell> destinations, List<ItemStack> plan) {
    List<Cell> cells = new ArrayList<>(destinations);
    List<ItemStack> values = new ArrayList<>(plan);
    if (clip.cut) {
      for (int id : clip.cells) {
        cells.add(new Cell(clip.page, id, clip.box() ? grid.slot(id) : null));
        values.add(ItemStack.f_41583_);
      }
    }
    values.replaceAll(s -> s == null ? ItemStack.f_41583_ : s);
    try {
      boolean ok = VerifiedWrites.commit(
          values,
          i -> {
            Cell c = cells.get(i);
            return c.slot == null ? read(p, d, c.page, c.index) : c.slot.m_7993_();
          },
          (i, value) -> {
            Cell c = cells.get(i);
            if (c.slot == null) write(p, d, c.page, c.index, value);
            else c.slot.m_5852_(value);
          },
          ItemStack::m_41777_,
          ItemStack::m_41728_);
      return ok ? "" : "转移被拒绝，已恢复原位";
    } catch (IllegalStateException failed) {
      return "转移恢复失败，请立即核对物品";
    }
  }

  record Clip(
      boolean cut,
      int page,
      int[] cells,
      List<ItemStack> stacks,
      WeakReference<AbstractContainerMenu> origin) {
    boolean box() {
      return this.page < 0;
    }
  }

  record Request(
      int token, String op, int source, int destination, int[] cells, int[] checks, int menu) {}
}
