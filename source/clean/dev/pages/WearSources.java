package dev.pages;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;

final class WearSources {
  private static final List<WearSources.Reader> readers = new ArrayList<>();
  private static final Set<WearSources.Reader> warned = new HashSet<>();

  private static void bind(String mod, WearSources.Factory factory) {
    if (ModList.get().isLoaded(mod)) {
      try {
        readers.add(factory.open());
      } catch (LinkageError | RuntimeException | ReflectiveOperationException var3) {
        LogUtils.getLogger().warn("Pocket Pages: incompatible equipment API {}", mod, var3);
      }
    }
  }

  static void visit(ServerPlayer p, Consumer<ItemStack> out) {
    p.m_6168_().forEach(out);

    for (WearSources.Reader reader : readers) {
      try {
        reader.visit(p, out);
      } catch (LinkageError | RuntimeException | ReflectiveOperationException var5) {
        if (warned.add(reader)) {
          LogUtils.getLogger().warn("Pocket Pages: unavailable equipment slots", var5);
        }
      }
    }
  }

  static {
    bind(
        "curios",
        () -> {
          Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
          Method get = api.getMethod("getCuriosInventory", LivingEntity.class);
          Method worn =
              Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler")
                  .getMethod("getEquippedCurios");
          return (p, out) -> {
            Optional<?> inv = ((LazyOptional) get.invoke(null, p)).resolve();
            if (!inv.isEmpty()) {
              IItemHandler slots = (IItemHandler) worn.invoke(inv.get());

              for (int i = 0; i < slots.getSlots(); i++) {
                out.accept(slots.getStackInSlot(i));
              }
            }
          };
        });
    bind(
        "accessories",
        () -> {
          Class<?> api = Class.forName("io.wispforest.accessories.api.AccessoriesCapability");
          Method get = api.getMethod("get", LivingEntity.class);
          Method containers = api.getMethod("getContainers");
          Method equipped =
              Class.forName("io.wispforest.accessories.api.AccessoriesContainer")
                  .getMethod("getAccessories");
          return (p, out) -> {
            Object cap = get.invoke(null, p);
            if (cap != null) {
              for (Object part : ((Map) containers.invoke(cap)).values()) {
                Container slots = (Container) equipped.invoke(part);

                for (int i = 0; i < slots.m_6643_(); i++) {
                  out.accept(slots.m_8020_(i));
                }
              }
            }
          };
        });
    bind(
        "travelersbackpack",
        () -> {
          Class<?> type = Class.forName("com.tiviacz.travelersbackpack.TravelersBackpack");
          Method integrated = type.getMethod("enableIntegration");
          Method get =
              Class.forName("com.tiviacz.travelersbackpack.capability.CapabilityUtils")
                  .getMethod("getWearingBackpack", Player.class);
          return (p, out) -> {
            if (!Boolean.TRUE.equals(integrated.invoke(null))) {
              out.accept((ItemStack) get.invoke(null, p));
            }
          };
        });
  }

  interface Factory {
    WearSources.Reader open() throws ReflectiveOperationException;
  }

  interface Reader {
    void visit(ServerPlayer var1, Consumer<ItemStack> var2) throws ReflectiveOperationException;
  }
}
