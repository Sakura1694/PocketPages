package dev.pages;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "pocketpages", value = Dist.CLIENT)
public class Client {
    static Component text(String s) {
        return Component.literal(s);
    }

    static Button button(int x, int y, int w, String label, Runnable action) {
        return Button.builder(text(label), b -> action.run()).bounds(x, y, w, 20).build();
    }

    static void page(int n) {
        Pages.NET.sendToServer(new Pages.Action("page", n, 0, "", 0.0D, 0));
    }

    static boolean inventory(Screen s) {
        return s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen;
    }

    static boolean visible(AbstractContainerScreen<?> s) {
        if (s instanceof InventoryScreen) return true;
        if (s instanceof CreativeModeInventoryScreen creative) return creative.isInventoryOpen();
        return false;
    }

    static boolean navigable(AbstractContainerScreen<?> s) {
        return visible(s) || Tools.chest(s);
    }

    static int menuId(AbstractContainerScreen<?> s) {
        return Tools.chest(s) ? s.getMenu().containerId : 0;
    }

    static int captured = -1;
    static final PageInput turns = new PageInput();

    @SubscribeEvent
    public static void init(ScreenEvent.Init.Post e) {
        turns.clear();
        captured = -1;
        BatchSelect.resetAll();
        Rails.init(e.getScreen());
        if (inventory(e.getScreen())) page(-1);
    }

    @SubscribeEvent
    public static void flush(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Screen screen = Minecraft.getInstance().screen;
        if (screen instanceof AbstractContainerScreen<?> s && navigable(s)) {
            Rails.tick(s);
            return;
        }
        turns.clear();
        Rails.reset();
        if (Minecraft.getInstance().screen == null) {
            Rails.close();
            BatchSelect.resetAll();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void scroll(ScreenEvent.MouseScrolled.Pre e) {
        if (e.getScreen() instanceof AbstractContainerScreen<?> s && navigable(s)
                && !Screen.hasShiftDown() && !Screen.hasControlDown() && !Screen.hasAltDown()
                && e.getScrollDelta() != 0.0D) {
            if (Rails.scroll(s, e.getMouseX(), e.getMouseY(), e.getScrollDelta())) {
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void drag(ScreenEvent.MouseDragged.Pre e) {
        if (e.getScreen() instanceof AbstractContainerScreen<?> s && navigable(s) && e.getMouseButton() == 0) {
            if (BatchSelect.onMouseDragged(s, e.getMouseX(), e.getMouseY(), e.getMouseButton())) {
                e.setCanceled(true);
                return;
            }
            if (Rails.drag(s, e.getMouseY())) {
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void release(ScreenEvent.MouseButtonReleased.Pre e) {
        BatchSelect.onMouseReleased();
        if (e.getButton() == captured) {
            if (captured == 0) Rails.grab = -1.0D;
            captured = -1;
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void click(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!(e.getScreen() instanceof AbstractContainerScreen<?> s) || !navigable(s)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Batch multi-select & quick batch transfer
        if (BatchSelect.onMousePressed(s, e.getMouseX(), e.getMouseY(), e.getButton())) {
            captured = e.getButton();
            e.setCanceled(true);
            return;
        }

        if (Rails.click(s, e.getMouseX(), e.getMouseY(), e.getButton()) || Rails.busy()) {
            captured = e.getButton();
            e.setCanceled(true);
            return;
        }

        ItemStack carried = s.getMenu().getCarried();
        if (!carried.isEmpty()) {
            Slot dest = s.getSlotUnderMouse();
            if (e.getButton() == 0 && !(s instanceof CreativeModeInventoryScreen) && !Screen.hasShiftDown()
                    && Pages.multiplier > 1 && Tools.main(dest) && dest.hasItem()
                    && carried.getMaxStackSize() > 1 && ItemStack.isSameItemSameTags(carried, dest.getItem())) {
                Pages.NET.sendToServer(new Pages.Action("deposit", dest.getSlotIndex(), 0, "", menuId(s), Pages.shown));
                captured = 0;
                e.setCanceled(true);
            }
            return;
        }

        if (Tools.chest(s)) return;
        Slot slot = s.getSlotUnderMouse();
        if (e.getButton() != 1 || slot == null || slot.container != mc.player.getInventory()) return;

        int i = slot.getSlotIndex();
        if (i < 0 || i >= 36) return;

        // Empty slot: only open paste menu if clipboard has item
        if (!slot.hasItem()) {
            if (ClientClipboard.hasItem() && !Screen.hasShiftDown()) {
                e.setCanceled(true);
                mc.setScreen(new EditorScreen(s, i, ItemStack.EMPTY, (int) e.getMouseX(), (int) e.getMouseY()));
            }
            return;
        }

        // Shift + Right-Click: keep vanilla half-stack pickup
        if (Screen.hasShiftDown()) {
            if (s instanceof InventoryScreen && mc.gameMode != null) {
                mc.gameMode.handleInventoryMouseClick(0, slot.index, 1, ClickType.PICKUP, mc.player);
                e.setCanceled(true);
            }
            return;
        }

        e.setCanceled(true);
        mc.setScreen(new EditorScreen(s, i, slot.getItem().copy(), (int) e.getMouseX(), (int) e.getMouseY()));
    }
}
