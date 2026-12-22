package dev.pages;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.registries.ForgeRegistries;

/** Keep inventory actions out of selected menus without changing server-side item routing. */
final class ScreenRules {
  static String key(AbstractContainerScreen<?> screen) {
    var menu = screen.m_6262_();
    try {
      var type = menu.m_6772_();
      if (type != null) {
        var id = ForgeRegistries.MENU_TYPES.getKey(type);
        if (id != null) return id.toString();
      }
    } catch (UnsupportedOperationException ignored) {
      // Some local-only menus aren't backed by a registered type.
    }
    return "screen/" + screen.getClass().getName();
  }

  static boolean quiet(AbstractContainerScreen<?> screen) {
    return !Client.inventory(screen)
        && !Pages.QUIET.get().isEmpty()
        && Pages.QUIET.get().contains(key(screen));
  }

  static void toggle(AbstractContainerScreen<?> screen) {
    if (Client.inventory(screen)) return;
    var rules = new ArrayList<String>(Pages.QUIET.get());
    String id = key(screen);
    boolean show = rules.removeIf(id::equals);
    if (!show) rules.add(id);
    Pages.QUIET.set(List.copyOf(rules));
    Pages.CLIENT_CONFIG.save();
    Rails.close();
    Rails.reset();
    ShelfGestures.reset();
    Client.turns.clear();
    QuickBar.reset();
    Tools.choosing = false;
    Tools.more = false;
    if (show) Tools.send(screen, "sync", 0);
  }

  static void clear() {
    Pages.QUIET.set(List.of());
    Pages.CLIENT_CONFIG.save();
  }
}
