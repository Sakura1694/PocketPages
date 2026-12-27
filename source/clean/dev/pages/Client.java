package dev.pages;

import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.ItemPickerMenu;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.minecraftforge.client.event.ScreenEvent.Init.Post;
import net.minecraftforge.client.event.ScreenEvent.MouseScrolled.Pre;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.registries.ForgeRegistries;

@EventBusSubscriber(
    modid = "pocketpages",
    value = {Dist.CLIENT})
public class Client {
  static boolean takingFromCatalogue;
  static int captured = -1;
  static final PageInput turns = new PageInput();

  static void overlay(Screen child) {
    ForgeHooksClient.pushGuiLayer(Minecraft.m_91087_(), child);
  }

  static void dismiss(Screen child) {
    Minecraft mc = Minecraft.m_91087_();
    if (mc.f_91080_ == child) {
      ForgeHooksClient.popGuiLayer(mc);
    }
  }

  static Component text(String s) {
    return Component.m_237113_(s);
  }

  static Button button(int x, int y, int w, String label, Runnable action) {
    return Button.m_253074_(text(label), b -> action.run()).m_252987_(x, y, w, 20).m_253136_();
  }

  @SubscribeEvent
  public static void tooltip(ItemTooltipEvent event) {
    if (EndlessFood.enabled(event.getItemStack()))
      event.getToolTip().add(Math.min(1, event.getToolTip().size()), text("§b不朽 §7· 食用后不消耗"));
    FoodTooltip.append(event.getItemStack(), event.getToolTip());
    CompoundTag worn = event.getItemStack().m_41737_("PocketWear");
    if (worn != null && !worn.m_128456_()) {
      event.getToolTip().add(text("§7穿戴即生效"));

      for (String key : new TreeSet<>(worn.m_128431_())) {
        ResourceLocation id = ResourceLocation.m_135820_(key);
        Attribute attribute =
            id == null ? null : (Attribute) ForgeRegistries.ATTRIBUTES.getValue(id);
        if (attribute != null) {
          double n = worn.m_128459_(key);
          event
              .getToolTip()
              .add(
                  Component.m_237113_((n >= 0.0 ? "§9+" : "§c") + PlayerScreen.fmt(n) + " ")
                      .m_7220_(Component.m_237115_(attribute.m_22087_())));
        }
      }
    }
  }

  @SubscribeEvent
  public static void login(LoggingIn e) {
    CompletableFuture.runAsync(Pinyin::warm);
  }

  @SubscribeEvent
  public static void logout(LoggingOut e) {
    Pages.categories = CategoryRules.DEFAULT;
    Pages.configReply = null;
    Pages.receipt = null;
    Pages.lastReply = null;
    PageFilter.lastReply = null;
    Pages.cheats = Pages.autoPickup = false;
    Pages.SIZE = 5;
    Pages.labels = new Directory(Pages.SIZE);
    Pages.rows = 3;
    Pages.firstRow = Pages.shown = Pages.clipboard = Pages.locks = Pages.rule = 0;
    Pages.mode = Pages.boxMode = Pages.boxId = Pages.revision = Pages.indexVersion = 0;
    Pages.boxLocks.clear();
    Pages.notice = "";
    Pages.hits = List.of();
    Arrays.fill(Pages.preview, null);
    Arrays.fill(Pages.selectionRows, null);
    turns.clear();
    Rails.reset();
    Rails.refresh();
    ShelfGestures.reset();
    captured = -1;
    takingFromCatalogue = false;
    HiddenInventory.clearClient();
    BindingScreen.clear();
  }

  static void page(int n) {
    Pages.NET.sendToServer(new Pages.Action("page", n, 0, "", 0.0, 0));
  }

  static boolean inventory(Screen s) {
    return s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen;
  }

  @SubscribeEvent
  public static void init(Post e) {
    Panels.release();
    turns.clear();
    takingFromCatalogue = false;
    captured = -1;
    ShelfGestures.reset();
    Rails.init(e.getScreen());
    if (e.getScreen() instanceof AbstractContainerScreen && !QuickBar.editing(e.getScreen()))
      QuickBar.reset();
    if (inventory(e.getScreen())) {
      page(-1);
    }
  }

  static boolean catalogue(AbstractContainerScreen<?> s) {
    return s instanceof CreativeModeInventoryScreen creative && !creative.m_258017_();
  }

  static void applyWindow(ItemStack[] cells) {
    Minecraft mc = Minecraft.m_91087_();
    if (mc.f_91074_ != null && mc.f_91074_.f_36096_.f_38840_ == 0 && mc.f_91074_.m_7500_()) {
      for (int i = 0; i < cells.length; i++) {
        mc.f_91074_.m_150109_().m_6836_(i + 9, cells[i]);
      }
    }
  }

  static boolean navigable(AbstractContainerScreen<?> s) {
    return inventory(s) || Tools.hasBag(s) && !ScreenRules.quiet(s);
  }

  static int menuId(AbstractContainerScreen<?> s) {
    return inventory(s) ? 0 : s.m_6262_().f_38840_;
  }

  @SubscribeEvent
  public static void flush(ClientTickEvent e) {
    if (e.phase == Phase.END) {
      if (Minecraft.m_91087_().f_91080_ instanceof AbstractContainerScreen<?> s && navigable(s)) {
        Rails.tick(s);
        ShelfGestures.tick(s);
        BindingScreen.showNext(s);
      } else {
        turns.clear();
        Rails.reset();
        ShelfGestures.reset();
        if (Minecraft.m_91087_().f_91080_ == null) {
          QuickBar.reset();
          BindingScreen.clear();
          Rails.close();
        }
      }
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGH)
  public static void scroll(Pre e) {
    if (e.getScreen() instanceof AbstractContainerScreen<?> s
        && navigable(s)
        && !Screen.m_96638_()
        && !Screen.m_96637_()
        && !Screen.m_96639_()
        && e.getScrollDelta() != 0.0) {
      if (Selection.active != null) {
        e.setCanceled(true);
      } else {
        if (ShelfGestures.scroll(s, e.getMouseX(), e.getMouseY(), e.getScrollDelta())
            || Rails.scroll(s, e.getMouseX(), e.getMouseY(), e.getScrollDelta())) {
          e.setCanceled(true);
        }
      }
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGH)
  public static void drag(net.minecraftforge.client.event.ScreenEvent.MouseDragged.Pre e) {
    if (e.getMouseButton() == 0 && Panels.move(e.getScreen(), e.getMouseX(), e.getMouseY())) {
      e.setCanceled(true);
    } else if (Selection.active != null && e.getScreen() == Selection.active.parent) {
      Selection.active.drag(e.getMouseX(), e.getMouseY(), e.getMouseButton());
      e.setCanceled(true);
    } else if (e.getScreen() instanceof AbstractContainerScreen<?> s
        && navigable(s)
        && ShelfGestures.drag(s, e.getMouseX(), e.getMouseY(), e.getMouseButton())) {
      e.setCanceled(true);
    } else {
      if (e.getScreen() instanceof AbstractContainerScreen<?> s
          && navigable(s)
          && e.getMouseButton() == 0
          && Rails.drag(s, e.getMouseY())) {
        e.setCanceled(true);
      }
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGH)
  public static void release(
      net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Pre e) {
    ShelfGestures.release(e.getButton());
    if (e.getButton() == 0) {
      Panels.release();
    }

    if (Selection.active != null) {
      Selection.active.button = -1;
    }

    if (takingFromCatalogue && e.getButton() == 0) {
      takingFromCatalogue = false;
      if (e.getScreen() instanceof CreativeModeInventoryScreen s
          && catalogue(s)
          && !((ItemPickerMenu) s.m_6262_()).m_142621_().m_41619_()
          && Rails.dropOnShelf(s, e.getMouseX(), e.getMouseY())) {
        e.setCanceled(true);
        return;
      }
    }

    if (e.getButton() == captured) {
      if (captured == 0) {
        Rails.grab = -1.0;
      }

      captured = -1;
      e.setCanceled(true);
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGH)
  public static void click(net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre e) {
    if (e.getScreen() instanceof AbstractContainerScreen<?> s && navigable(s)) {
      Minecraft mc = Minecraft.m_91087_();
      if (mc.f_91074_ != null) {
        if (e.getButton() == 0) {
          takingFromCatalogue = false;
        }

        if (Panels.press(s, e.getMouseX(), e.getMouseY(), e.getButton())) {
          captured = e.getButton();
          e.setCanceled(true);
        } else if (Selection.active != null) {
          String tool = Tools.toolbar(s, e.getMouseX(), e.getMouseY(), null);
          if (!tool.isEmpty()) {
            if (e.getButton() == 0) {
              Selection.active.tool(tool);
            }
          } else {
            Rails.Grid grid = Rails.grid(s);
            if (grid != null) {
              Selection.active.click(grid, e.getMouseX(), e.getMouseY(), e.getButton());
            }
          }

          captured = e.getButton();
          e.setCanceled(true);
        } else if (Tools.toolbar(s, e.getMouseX(), e.getMouseY(), null).isEmpty()) {
          if (!ShelfGestures.press(s, e.getMouseX(), e.getMouseY(), e.getButton())
              && !Rails.click(s, e.getMouseX(), e.getMouseY(), e.getButton())
              && !Rails.busy()) {
            ItemStack carried = s.m_6262_().m_142621_();
            if (carried.m_41619_()) {
              Slot slot = s.getSlotUnderMouse();
              if (catalogue(s)
                  && e.getButton() == 0
                  && slot != null
                  && slot.f_40218_ != mc.f_91074_.m_150109_()
                  && slot.m_6657_()
                  && !Screen.m_96638_()) {
                takingFromCatalogue = true;
              }

              if (e.getButton() == 1
                  && (QuickBar.editing(s) || Screen.m_96639_())
                  && slot != null
                  && (slot.m_6657_() || Pages.clipboard != 0)
                  && !Screen.m_96638_()) {
                int i;
                if (PlayerSlots.belongs(slot, mc.f_91074_)) {
                  i = slot.getSlotIndex();
                  if (i < 0 || i > 40 || i >= 36 && slot.m_7993_().m_41619_()) {
                    return;
                  }
                } else {
                  BoxGrid grid = Tools.storage(s);
                  if (grid == null || !grid.cells().contains(slot)) {
                    return;
                  }

                  i = BoxGrid.address(slot);
                }

                e.setCanceled(true);
                overlay(
                    new ItemEditorScreen(
                        s, i, slot.m_7993_().m_41777_(), (int) e.getMouseX(), (int) e.getMouseY()));
              }
            }
          } else {
            captured = e.getButton();
            e.setCanceled(true);
          }
        }
      }
    }
  }
}
