package net.minecraft.world.item;

import net.minecraft.nbt.*;

public class ItemStack {
  public static boolean m_41656_(ItemStack a, ItemStack b) {
    return a.item == b.item;
  }

  public int m_41773_() { return source.m_128451_("damage"); }

  public Rarity m_41791_() { return Rarity.values()[source.m_128451_("rarity")]; }

  public int m_41776_() {
    return source.m_128451_("damageLimit");
  }

  public void m_41754_(int time) {}

  public ItemStack(net.minecraft.world.level.ItemLike type) {
    this(1);
    item = (Item) type;
  }

  public void m_41774_(int amount) {
    count -= amount;
  }

  public ItemStack getCraftingRemainingItem() {
    return f_41583_;
  }

  public void m_41764_(int n) {
    count = n;
  }

  public Item item;
  public UseAnim anim = UseAnim.NONE;

  public Item m_41720_() {
    return item;
  }

  public UseAnim m_41780_() {
    return anim;
  }

  public boolean m_41614_() {
    return anim == UseAnim.EAT;
  }

  public boolean m_41782_() {
    return !source.m_128456_();
  }

  public CompoundTag m_41783_() {
    return source;
  }

  public CompoundTag m_41784_() {
    return source;
  }

  public void m_41749_(String key) {
    source.m_128473_(key);
  }

  public static boolean m_150942_(ItemStack a, ItemStack b) {
    return a.item == b.item && a.source.m_128461_("variant").equals(b.source.m_128461_("variant"));
  }

  public static boolean m_41728_(ItemStack a, ItemStack b) {
    return a.count == b.count && a.item == b.item;
  }

  public boolean areCapsCompatible(ItemStack other) {
    return other != null && source.equals(other.source);
  }

  public void m_41751_(CompoundTag tag) {
    source = tag == null ? new CompoundTag() : tag.m_6426_();
  }

  public static final ItemStack f_41583_ = new ItemStack(0);
  int count;
  CompoundTag source = new CompoundTag();

  public ItemStack(int x) {
    count = x;
  }

  public ItemStack m_41777_() {
    return m_255036_(count);
  }

  public int m_41741_() {
    return source.m_128441_("cap") ? source.m_128451_("cap") : 64;
  }

  public int m_41613_() {
    return count;
  }

  public boolean m_41619_() {
    return count <= 0;
  }

  public ItemStack m_255036_(int x) {
    ItemStack copy = new ItemStack(x);
    copy.source = source.m_6426_();
    copy.item = item;
    copy.anim = anim;
    return copy;
  }

  public CompoundTag m_41739_(CompoundTag t) {
    t.m_128391_(source);
    t.m_128344_("Count", (byte) count);
    return t;
  }

  public static ItemStack m_41712_(CompoundTag t) {
    ItemStack item = new ItemStack(t.m_128451_("Count"));
    item.source = t.m_6426_();
    return item;
  }
}
