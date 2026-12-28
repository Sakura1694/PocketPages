package dev.pages;

import static dev.pages.Regression.check;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

/**
 * Phase 3 regression check for third-party tech mod IItemHandler compatibility:
 * - Super-64 Storage Drawer (slotLimit = 2048)
 * - Filter slot (isItemValid=true, insertItem simulate rejects non-matching NBT/item)
 * - Read-only / output slot (rejects inserts, allows valid extract)
 * - Virtual / ghost / black-hole slot (swallows insert or emits phantom items without decrementing)
 * - Partial-insert failure with strict rollback (zero item loss, zero duplication)
 * - Full NBT & ForgeCaps preservation across writes and rollbacks
 */
final class ItemHandlerCheck {
  private static final Item TEST_ITEM = new Item();

  private static ItemStack taggedStack(int count, String variant, String capsMarker) {
    ItemStack s = new ItemStack(TEST_ITEM);
    s.m_41764_(count);
    CompoundTag tag = new CompoundTag();
    tag.m_128359_("variant", variant);
    tag.m_128405_("energy", 9001);
    CompoundTag caps = new CompoundTag();
    caps.m_128359_("cap_id", capsMarker);
    tag.m_128365_("ForgeCaps", caps);
    s.m_41751_(tag);
    return s;
  }

  /** Simulates a Storage Drawer holding up to 2048 items per slot. */
  private static final class SuperDrawerHandler implements IItemHandler {
    ItemStack stored;
    final int cap;
    boolean failRealPartial = false;

    SuperDrawerHandler(ItemStack initial, int cap) {
      this.stored = initial.m_41777_();
      this.cap = cap;
    }

    @Override public int getSlots() { return 1; }
    @Override public ItemStack getStackInSlot(int slot) { return stored.m_41777_(); }
    @Override public int getSlotLimit(int slot) { return cap; }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return !stack.m_41619_(); }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
      if (stack.m_41619_()) return ItemStack.f_41583_;
      if (!stored.m_41619_() && !ItemStack.m_150942_(stored, stack)) return stack.m_41777_();
      int cur = stored.m_41619_() ? 0 : stored.m_41613_();
      int space = Math.max(0, cap - cur);
      int accept = Math.min(stack.m_41613_(), space);
      if (!simulate && failRealPartial && accept > 1) {
        accept = 1; // Unexpected partial write failure
      }
      if (accept <= 0) return stack.m_41777_();
      if (!simulate) {
        stored = stack.m_255036_(cur + accept);
      }
      int rem = stack.m_41613_() - accept;
      return rem <= 0 ? ItemStack.f_41583_ : stack.m_255036_(rem);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
      if (stored.m_41619_() || amount <= 0) return ItemStack.f_41583_;
      int take = Math.min(amount, stored.m_41613_());
      ItemStack out = stored.m_255036_(take);
      if (!simulate) {
        int left = stored.m_41613_() - take;
        stored = left <= 0 ? ItemStack.f_41583_ : stored.m_255036_(left);
      }
      return out;
    }
  }

  /** Simulates a virtual/ghost/black-hole slot that swallows inserts and dupes extracts. */
  private static final class VirtualGhostHandler implements IItemHandler {
    final ItemStack template;

    VirtualGhostHandler(ItemStack template) {
      this.template = template.m_41777_();
    }

    @Override public int getSlots() { return 1; }
    @Override public ItemStack getStackInSlot(int slot) { return template.m_41777_(); }
    @Override public int getSlotLimit(int slot) { return 64; }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return true; }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
      return ItemStack.f_41583_; // Black hole: claims accepted without storing!
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
      return template.m_255036_(Math.min(amount, template.m_41613_())); // Phantom dupe!
    }
  }

  /** Simulates a read-only output slot: rejects all inserts, allows extraction. */
  private static final class ReadOnlyOutputHandler implements IItemHandler {
    ItemStack stored;

    ReadOnlyOutputHandler(ItemStack initial) {
      this.stored = initial.m_41777_();
    }

    @Override public int getSlots() { return 1; }
    @Override public ItemStack getStackInSlot(int slot) { return stored.m_41777_(); }
    @Override public int getSlotLimit(int slot) { return 64; }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return true; }
    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack.m_41777_(); }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
      if (stored.m_41619_() || amount <= 0) return ItemStack.f_41583_;
      int take = Math.min(amount, stored.m_41613_());
      ItemStack out = stored.m_255036_(take);
      if (!simulate) {
        int left = stored.m_41613_() - take;
        stored = left <= 0 ? ItemStack.f_41583_ : stored.m_255036_(left);
      }
      return out;
    }
  }

  /** Simulates a filter slot: isItemValid returns true, but insertItem(simulate=true) rejects wrong NBT. */
  private static final class FilterNbtHandler implements IItemHandler {
    ItemStack stored = ItemStack.f_41583_;
    final String requiredVariant;

    FilterNbtHandler(String requiredVariant) {
      this.requiredVariant = requiredVariant;
    }

    @Override public int getSlots() { return 1; }
    @Override public ItemStack getStackInSlot(int slot) { return stored.m_41777_(); }
    @Override public int getSlotLimit(int slot) { return 64; }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return true; }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
      if (stack.m_41619_()) return ItemStack.f_41583_;
      if (!requiredVariant.equals(stack.m_41783_().m_128461_("variant"))) {
        return stack.m_41777_();
      }
      if (!stored.m_41619_() && !ItemStack.m_150942_(stored, stack)) return stack.m_41777_();
      int cur = stored.m_41619_() ? 0 : stored.m_41613_();
      int accept = Math.min(stack.m_41613_(), 64 - cur);
      if (accept <= 0) return stack.m_41777_();
      if (!simulate) stored = stack.m_255036_(cur + accept);
      int rem = stack.m_41613_() - accept;
      return rem <= 0 ? ItemStack.f_41583_ : stack.m_255036_(rem);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
      if (stored.m_41619_() || amount <= 0) return ItemStack.f_41583_;
      int take = Math.min(amount, stored.m_41613_());
      ItemStack out = stored.m_255036_(take);
      if (!simulate) {
        int left = stored.m_41613_() - take;
        stored = left <= 0 ? ItemStack.f_41583_ : stored.m_255036_(left);
      }
      return out;
    }
  }

  static void run() {
    ItemStack alpha16 = taggedStack(16, "alpha", "capA");
    ItemStack alpha16DiffCap = taggedStack(16, "alpha", "capB");
    ItemStack beta16 = taggedStack(16, "beta", "capA");

    // 0. Exact equality distinguishes ForgeCaps differences even when item+count+variant match
    check(!ItemHandlerGuard.exactEqual(alpha16, alpha16DiffCap));
    check(ItemHandlerGuard.exactEqual(alpha16, alpha16.m_41777_()));

    // 1. Super-64 Storage Drawer: insert beyond 64, extract cleanly, partial failure rolls back
    var drawer = new SuperDrawerHandler(taggedStack(500, "alpha", "capA"), 2048);
    var insOk = ItemHandlerGuard.insertTransactional(drawer, 0, alpha16, false);
    check(insOk.ok() && insOk.inserted() == 16 && insOk.remainder().m_41619_()
        && drawer.getStackInSlot(0).m_41613_() == 516);
    var extOk = ItemHandlerGuard.extractTransactional(drawer, 0, 100);
    check(extOk.ok() && extOk.extracted().m_41613_() == 100
        && ItemHandlerGuard.exactEqual(extOk.extracted(), taggedStack(100, "alpha", "capA"))
        && drawer.getStackInSlot(0).m_41613_() == 416);

    // Unexpected partial failure on real write when exact insert requested -> rolls back cleanly
    drawer.failRealPartial = true;
    var insFail = ItemHandlerGuard.insertTransactional(drawer, 0, alpha16, false);
    check(!insFail.ok() && insFail.inserted() == 0 && insFail.rolledBack()
        && ItemHandlerGuard.exactEqual(insFail.remainder(), alpha16)
        && drawer.getStackInSlot(0).m_41613_() == 416);

    // 2. Virtual / ghost / black-hole slot: black-hole insert rejected, phantom extract rejected (zero dupe)
    var ghost = new VirtualGhostHandler(taggedStack(32, "alpha", "capA"));
    var ghostIns = ItemHandlerGuard.insertTransactional(ghost, 0, alpha16, false);
    check(!ghostIns.ok() && ghostIns.inserted() == 0
        && ItemHandlerGuard.exactEqual(ghostIns.remainder(), alpha16));
    var ghostExt = ItemHandlerGuard.extractTransactional(ghost, 0, 16);
    check(!ghostExt.ok() && ghostExt.extracted().m_41619_());

    // 3. Read-only output slot: insert rejected via simulate=true; extract succeeds with conservation
    var readOnly = new ReadOnlyOutputHandler(alpha16);
    check(!ItemHandlerGuard.canTransitionSimulated(readOnly, 0, ItemStack.f_41583_, alpha16));
    var roIns = ItemHandlerGuard.insertTransactional(readOnly, 0, alpha16, false);
    check(!roIns.ok() && readOnly.getStackInSlot(0).m_41613_() == 16);
    var roExt = ItemHandlerGuard.extractTransactional(readOnly, 0, 10);
    check(roExt.ok() && roExt.extracted().m_41613_() == 10 && readOnly.getStackInSlot(0).m_41613_() == 6);

    // 4. Filter slot: isItemValid=true, simulate=true rejects beta while accepting alpha with exact NBT+Caps
    var filter = new FilterNbtHandler("alpha");
    check(!ItemHandlerGuard.canTransitionSimulated(filter, 0, ItemStack.f_41583_, beta16));
    check(ItemHandlerGuard.canTransitionSimulated(filter, 0, ItemStack.f_41583_, alpha16));
    var filtReject = ItemHandlerGuard.insertTransactional(filter, 0, beta16, false);
    check(!filtReject.ok() && filter.getStackInSlot(0).m_41619_());
    var filtAccept = ItemHandlerGuard.insertTransactional(filter, 0, alpha16, false);
    check(filtAccept.ok() && ItemHandlerGuard.exactEqual(filter.getStackInSlot(0), alpha16));

    // 5. Partial insert allowed mode (when drawer has only 10 space left)
    var nearFull = new SuperDrawerHandler(taggedStack(2038, "alpha", "capA"), 2048);
    var exactTooBig = ItemHandlerGuard.insertTransactional(nearFull, 0, alpha16, false);
    check(!exactTooBig.ok() && nearFull.getStackInSlot(0).m_41613_() == 2038);
    var partialOk = ItemHandlerGuard.insertTransactional(nearFull, 0, alpha16, true);
    check(partialOk.ok() && partialOk.inserted() == 10
        && partialOk.remainder().m_41613_() == 6
        && nearFull.getStackInSlot(0).m_41613_() == 2048);

    // 6. Dedicated-server PacketLimiter: burst absorption, flood cap, player isolation & logout cleanup
    PacketLimiter.clearAll();
    java.util.UUID pA = java.util.UUID.randomUUID();
    java.util.UUID pB = java.util.UUID.randomUUID();
    long t0 = 5_000_000_000L;
    for (int i = 0; i < 160; i++) check(PacketLimiter.allow(pA, t0));
    check(!PacketLimiter.allow(pA, t0));
    check(PacketLimiter.allow(pB, t0));
    check(PacketLimiter.allow(pA, t0 + 100_000_000L)); // 0.1s * 60/s = 6 tokens
    PacketLimiter.clear(pA);
    check(PacketLimiter.allow(pA, t0));
    PacketLimiter.clearAll();

    System.out.println(
        "PASS Phase 3+5 third-party IItemHandler & PacketLimiter: super-64 drawer, filter slot,"
            + " read-only slot, virtual/ghost slot, rollback, NBT/ForgeCaps & rate limiter");
  }
}
