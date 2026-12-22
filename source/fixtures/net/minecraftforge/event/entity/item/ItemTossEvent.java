package net.minecraftforge.event.entity.item;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

public class ItemTossEvent {
  public Player p;
  public ItemEntity e = new ItemEntity();
  public boolean cancelled;

  public Player getPlayer() {
    return p;
  }

  public ItemEntity getEntity() {
    return e;
  }

  public void setCanceled(boolean v) {
    cancelled = v;
  }
}
