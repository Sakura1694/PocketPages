package net.minecraft.world.entity.player;

import net.minecraft.world.inventory.*;

public class Player extends net.minecraft.world.entity.LivingEntity {
  public net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();

  public net.minecraft.nbt.CompoundTag getPersistentData() {
    return saved;
  }

  public net.minecraft.world.item.ItemStack using;

  public net.minecraft.world.item.ItemStack m_21211_() {
    return using;
  }

  public int m_21212_() {
    return 0;
  }

  public InventoryMenu f_36095_ = new InventoryMenu();
  public AbstractContainerMenu f_36096_ = f_36095_;
  public Inventory inv = new Inventory();

  public Inventory m_150109_() {
    return inv;
  }
}
