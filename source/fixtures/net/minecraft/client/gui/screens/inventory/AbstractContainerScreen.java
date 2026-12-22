package net.minecraft.client.gui.screens.inventory;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class AbstractContainerScreen<T extends AbstractContainerMenu> extends Screen {
  private final T menu;

  public AbstractContainerScreen(T menu) {
    super(null);
    this.menu = menu;
  }

  public T m_6262_() {
    return menu;
  }
}
