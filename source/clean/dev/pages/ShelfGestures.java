package dev.pages;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class ShelfGestures {
  private static ShelfGestures.Mode activeMode = ShelfGestures.Mode.NONE;
  private static int activeButton = -1;
  private static ItemStack matchItem = ItemStack.f_41583_;
  private static SwipePath path;
  private static SplitPlan split;
  private static int firstCell, page, menu, firstRow;
  private static boolean crossed;
  private static final Map<Integer, Integer> pending = new LinkedHashMap<>();
  private static int lastPage = -1, lastMenu = -1;
  private static long lastLmbTime = 0L;
  private static int lastLmbCell = -1;
  private static final Field RMB = tweak("rmbTweak");
  private static final Field WHEEL = tweak("wheelTweak");

  private static Field tweak(String key) {
    try {
      return Class.forName("yalter.mousetweaks.Config", false, ShelfGestures.class.getClassLoader())
          .getField(key);
    } catch (ReflectiveOperationException | LinkageError | SecurityException missing) {
      return null;
    }
  }

  private static boolean enabled(Field field) {
    try {
      return field == null || field.getBoolean(null);
    } catch (IllegalAccessException | RuntimeException | LinkageError missing) {
      return true;
    }
  }

  static void reset() {
    activeMode = Mode.NONE;
    activeButton = -1;
    matchItem = ItemStack.f_41583_;
    path = null;
    split = null;
    pending.clear();
  }

  static boolean sweeping() {
    return activeMode == Mode.NATIVE
        || activeMode == Mode.HOTBAR
        || activeMode == Mode.STORE
        || activeMode == Mode.TAKE;
  }

  private static boolean valid(AbstractContainerScreen<?> s) {
    if (Client.menuId(s) != menu
        || Pages.shown != page
        || Pages.firstRow != firstRow
        || Tools.lockMode
        || Rails.busy()) return false;
    if (activeMode != Mode.NATIVE && activeMode != Mode.TAKE && !Rails.open(s)) return false;
    ItemStack held = s.m_6262_().m_142621_();
    if (sweeping())
      return held.m_41619_()
          && (MachineSlots.matches(s.m_6262_())
              || Workbench.matches(s.m_6262_())
              || Tools.chest(s)
              || Client.inventory(s) && Rails.open(s));
    return activeMode == Mode.RMB_PLACE
        ? ItemStack.m_150942_(held, matchItem)
        : ItemStack.m_41728_(held, matchItem);
  }

  static SplitPlan preview(AbstractContainerScreen<?> s) {
    return split != null && split.preview() && valid(s) ? split : null;
  }

  private static void flush() {
    if (pending.isEmpty()) return;
    int[] ids = pending.keySet().stream().mapToInt(Integer::intValue).toArray();
    int[] checks = pending.values().stream().mapToInt(Integer::intValue).toArray();
    Pages.NET.sendToServer(new Operations.Request(0, "sweep", page, page, ids, checks, menu));
    pending.clear();
  }

  static void tick(AbstractContainerScreen<?> s) {
    if (activeMode == Mode.NONE) return;
    if (!valid(s)) {
      reset();
      return;
    }
    if (sweeping()) {
      flush();
      if (!Screen.m_96638_()) reset();
    }
  }

  static void release(int button) {
    if (button != activeButton) return;
    if (Minecraft.m_91087_().f_91080_ instanceof AbstractContainerScreen<?> s && valid(s)) {
      if (sweeping()) flush();
      else if (split != null) {
        int[] ids = split.cells();
        if (split.preview()) sendOp(s, 1, false, ids);
        else if (ids.length == 1) sendOp(s, 0, false, ids);
        else {
          Rails.Cell at = Rails.cellData(firstCell);
          if (!crossed && at != null && !at.locked()) sendOp(s, 0, false, new int[] {firstCell});
        }
      }
    }
    reset();
  }

  // Keep native slots on one side of a gesture. Crafting results require a separate click.
  private static int nativeHit(AbstractContainerScreen<?> s, Rails.Grid grid, double x, double y) {
    if (grid != null && grid.panel(x, y)) return -1;
    var player = Minecraft.m_91087_().f_91074_;
    double u = x - s.getGuiLeft(), v = y - s.getGuiTop();
    for (Slot slot : s.m_6262_().f_38839_) {
      if (!slot.m_6659_()
          || u < slot.f_40220_ - 1
          || u >= slot.f_40220_ + 17
          || v < slot.f_40221_ - 1
          || v >= slot.f_40221_ + 17) continue;
      if (MachineSlots.matches(s.m_6262_())) {
        if (activeMode == Mode.NATIVE
            && PlayerSlots.belongs(slot, player)
                != PlayerSlots.belongs(s.m_6262_().m_38853_(firstCell - BoxGrid.BASE), player))
          return -1;
        return BoxGrid.address(slot);
      }
      boolean input = Workbench.input(slot);
      if (!input && !PlayerSlots.belongs(slot, player)) return -1;
      if (activeMode == Mode.NATIVE
          && input != Workbench.input(s.m_6262_().m_38853_(firstCell - BoxGrid.BASE))) return -1;
      return BoxGrid.address(slot);
    }
    return -1;
  }

  private static int hotbarHit(AbstractContainerScreen<?> s, Rails.Grid grid, double x, double y) {
    var player = Minecraft.m_91087_().f_91074_;
    if (player == null || grid == null || grid.panel(x, y)) return -1;
    double u = x - s.getGuiLeft(), v = y - s.getGuiTop();
    for (Slot slot : s.m_6262_().f_38839_) {
      int id = slot.getSlotIndex();
      if (id >= 0
          && id < 9
          && slot.m_6659_()
          && PlayerSlots.belongs(slot, player)
          && u >= slot.f_40220_ - 1
          && u < slot.f_40220_ + 17
          && v >= slot.f_40221_ - 1
          && v < slot.f_40221_ + 17) return id;
    }
    return -1;
  }

  private static int boxHit(AbstractContainerScreen<?> s, Rails.Grid grid, double x, double y) {
    if (grid != null && grid.panel(x, y)) return -1;
    BoxGrid box = Tools.storage(s);
    if (box == null) return -1;
    double u = x - s.getGuiLeft(), v = y - s.getGuiTop();
    for (Slot slot : box.cells()) {
      if (slot.m_6659_()
          && u >= slot.f_40220_ - 1
          && u < slot.f_40220_ + 17
          && v >= slot.f_40221_ - 1
          && v < slot.f_40221_ + 17) return BoxGrid.address(slot);
    }
    return -1;
  }

  static boolean press(AbstractContainerScreen<?> s, double mx, double my, int button) {
    if (Tools.lockMode
        || Rails.busy()
        || s instanceof CreativeModeInventoryScreen
        || activeMode != Mode.NONE) return false;
    Rails.Grid g = Rails.grid(s);
    int cell = g == null ? -1 : g.cell(mx, my);
    ItemStack held = s.m_6262_().m_142621_();
    if (!Pages.SWIPES.get() && cell < 9 && Screen.m_96638_()) return false;
    boolean nativeMenu =
        button == 0
            && Screen.m_96638_()
            && held.m_41619_()
            && (Workbench.matches(s.m_6262_()) || MachineSlots.matches(s.m_6262_()));
    boolean quick =
        nativeMenu
            || button == 0
                && Screen.m_96638_()
                && held.m_41619_()
                && (Tools.chest(s) || Client.inventory(s) && Rails.open(s));
    if (nativeMenu && cell < 9) cell = nativeHit(s, g, mx, my);
    else {
      if (quick && cell < 9 && Rails.open(s)) cell = hotbarHit(s, g, mx, my);
      if (quick && cell < 0) cell = boxHit(s, g, mx, my);
    }
    if (cell < 0 || cell < 9 && !quick) return false;
    if (button == 0 && !Screen.m_96638_()) {
      long now = Util.m_137550_();
      if (cell == lastLmbCell
          && lastMenu == Client.menuId(s)
          && lastPage == Pages.shown
          && now - lastLmbTime < 250L) {
        lastLmbCell = -1;
        sendOp(s, 3, false, new int[] {cell});
        return true;
      }
      lastLmbTime = now;
      lastLmbCell = cell;
      lastMenu = Client.menuId(s);
      lastPage = Pages.shown;
    } else lastLmbCell = -1;
    if (nativeMenu && cell >= BoxGrid.BASE) activeMode = Mode.NATIVE;
    else if (quick)
      activeMode = cell < 9 ? Mode.HOTBAR : cell >= BoxGrid.BASE ? Mode.TAKE : Mode.STORE;
    else if (button == 1 && !held.m_41619_() && enabled(RMB)) activeMode = Mode.RMB_PLACE;
    else if (button == 0 && !held.m_41619_() && !Screen.m_96638_()) {
      activeMode = Mode.LMB_EVEN_SPLIT;
      split = new SplitPlan(held.m_41613_(), Storage.base(held));
    } else return false;
    activeButton = button;
    menu = Client.menuId(s);
    page = Pages.shown;
    firstRow = Pages.firstRow;
    firstCell = cell;
    crossed = false;
    matchItem = held.m_41777_();
    path = new SwipePath(mx, my, cell);
    drag(s, mx, my, button);
    return true;
  }

  private static void visit(AbstractContainerScreen<?> s, int cell) {
    if (cell != firstCell) crossed = true;
    if (activeMode == Mode.NATIVE) {
      Minecraft mc = Minecraft.m_91087_();
      Slot slot = s.m_6262_().m_38853_(cell - BoxGrid.BASE);
      if (slot.m_6657_()
          && mc.f_91072_ != null
          && mc.f_91074_ != null
          && slot.m_8010_(mc.f_91074_)) {
        mc.f_91072_.m_171799_(menu, slot.f_40219_, 0, ClickType.QUICK_MOVE, mc.f_91074_);
      }
      return;
    }
    if (activeMode == Mode.HOTBAR) {
      ItemStack item = Minecraft.m_91087_().f_91074_.m_150109_().m_8020_(cell);
      if (!item.m_41619_()) pending.put(cell, Pages.fingerprint(item));
      return;
    }
    if (activeMode == Mode.TAKE) {
      Slot slot = Tools.storage(s).slot(cell);
      if (slot != null
          && slot.m_6657_()
          && !(Pages.boxId == menu && Pages.boxLocks.get(slot.f_40219_)))
        pending.put(cell, Pages.fingerprint(slot.m_7993_()));
      return;
    }
    Rails.Cell data = Rails.cellData(cell);
    if (data == null || data.locked()) return;
    ItemStack at = data.item();
    switch (activeMode) {
      case STORE -> {
        if (!at.m_41619_()) pending.put(cell, data.check());
      }
      case RMB_PLACE -> sendOp(s, 0, true, new int[] {cell});
      case LMB_EVEN_SPLIT -> {
        if (at.m_41619_() || ItemStack.m_150942_(at, matchItem)) split.add(cell, at.m_41613_());
        if (split.preview()) lastLmbCell = -1;
      }
      default -> {}
    }
  }

  static boolean drag(AbstractContainerScreen<?> s, double mx, double my, int button) {
    if (activeMode == Mode.NONE || activeButton != button) return false;
    if (!valid(s)) {
      reset();
      return true;
    }
    if (sweeping() && !Screen.m_96638_()) {
      flush();
      reset();
      return true;
    }
    Rails.Grid g = Rails.grid(s);
    if (activeMode == Mode.NATIVE)
      path.move(mx, my, (x, y) -> nativeHit(s, g, x, y), id -> visit(s, id));
    else if (activeMode == Mode.HOTBAR)
      path.move(mx, my, (x, y) -> hotbarHit(s, g, x, y), id -> visit(s, id));
    else if (activeMode == Mode.TAKE)
      path.move(mx, my, (x, y) -> boxHit(s, g, x, y), id -> visit(s, id));
    else if (g != null) path.move(mx, my, g::cell, id -> visit(s, id));
    return true;
  }

  static boolean scroll(AbstractContainerScreen<?> s, double mx, double my, double delta) {
    if (activeMode != Mode.NONE) return true;
    if (!enabled(WHEEL) || delta == 0.0 || Tools.lockMode || Rails.busy()) {
      return false;
    } else if (!Client.inventory(s) && !(s instanceof CreativeModeInventoryScreen)) {
      Rails.Grid g = Rails.grid(s);
      if (g != null && g.shelf() != null && g.panel(mx, my)) {
        int cell = g.cell(mx, my);
        if (cell < 9) {
          return false;
        } else {
          ItemStack carried = s.m_6262_().m_142621_();
          if (delta > 0.0 && !carried.m_41619_()) {
            sendOp(s, 0, true, new int[] {cell});
            return true;
          } else {
            return false;
          }
        }
      } else {
        return false;
      }
    } else {
      return false;
    }
  }

  private static void sendOp(AbstractContainerScreen<?> s, int op, boolean single, int[] targets) {
    Pages.NET.sendToServer(
        new ShelfOps.Request(op, Client.menuId(s), Pages.shown, single, targets));
  }

  private static enum Mode {
    NONE,
    RMB_PLACE,
    LMB_EVEN_SPLIT,
    NATIVE,
    HOTBAR,
    STORE,
    TAKE;
  }
}
