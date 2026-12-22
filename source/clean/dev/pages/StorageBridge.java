package dev.pages;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.SlotItemHandler;

final class StorageBridge {
  private static final String CORE = "net.p3pp3rf1y.sophisticatedcore.common.gui.";
  private static final ClassValue<Optional<Class<?>>> TYPES =
      new ClassValue<Optional<Class<?>>>() {
        protected Optional<Class<?>> computeValue(Class<?> type) {
          for (Class<?> c = type; c != null && c != Slot.class; c = c.getSuperclass()) {
            if (c.getName()
                .equals("net.p3pp3rf1y.sophisticatedcore.common.gui.StorageInventorySlot")) {
              return Optional.of(c);
            }
          }

          return Optional.empty();
        }
      };

  static boolean storageMenu(AbstractContainerMenu menu) {
    return base(menu) != null;
  }

  private static Class<?> base(AbstractContainerMenu menu) {
    for (Class<?> c = menu.getClass(); c != null; c = c.getSuperclass()) {
      if (c.getName()
          .equals("net.p3pp3rf1y.sophisticatedcore.common.gui.StorageContainerMenuBase")) {
        return c;
      }
    }

    return null;
  }

  static BoxGrid detect(AbstractContainerMenu menu, Player p) {
    if (!PlayerSlots.present(menu, p)) {
      return null;
    } else {
      try {
        Class<?> base = base(menu);
        int count = (Integer) base.getMethod("getNumberOfStorageInventorySlots").invoke(menu);
        int rows = (Integer) base.getMethod("getNumberOfRows").invoke(menu);
        if (!GridShape.validStorage(count, rows)) {
          return null;
        } else {
          Set<Slot> usable = Collections.newSetFromMap(new IdentityHashMap<>());
          usable.addAll(menu.f_38839_);
          ArrayList<Slot> positions = new ArrayList<>(count);
          Object store = null;
          int i = 0;

          while (i < count) {
            Slot slot = menu.m_38853_(i);
            if (slot.f_40219_ == i
                && slot.getSlotIndex() == i
                && slot instanceof SlotItemHandler wrapped
                && storageSlot(slot)) {
              IItemHandler h = wrapped.getItemHandler();
              if (h instanceof IItemHandlerModifiable
                  && h.getSlots() == count
                  && (store == null || store == h)) {
                store = h;
                positions.add(usable.contains(slot) ? slot : null);
                i++;
                continue;
              }

              return null;
            }

            return null;
          }

          List<Slot> cells = positions.stream().filter(Objects::nonNull).toList();
          return cells.isEmpty() ? null : new BoxGrid(count / rows, rows, cells, positions);
        }
      } catch (RuntimeException | LinkageError | ReflectiveOperationException var12) {
        return null;
      }
    }
  }

  static boolean storageSlot(Slot slot) {
    return TYPES.get(slot.getClass()).isPresent();
  }

  static boolean restricted(Slot slot) {
    if (slot != null && slot.m_6659_() && slot.m_6641_() > 0) {
      Optional<Class<?>> type = TYPES.get(slot.getClass());
      if (type.isEmpty()) {
        return false;
      } else {
        try {
          return (Boolean) type.get().getMethod("isInfinite").invoke(slot);
        } catch (NoSuchMethodException var3) {
          return slot.m_6641_() > 64;
        } catch (RuntimeException | LinkageError | ReflectiveOperationException var4) {
          return true;
        }
      }
    } else {
      return true;
    }
  }
}
