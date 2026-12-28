package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

/**
 * Conservation-first guard for ForgeCapabilities.ITEM_HANDLER / IItemHandler interactions.
 * - Enforces simulate=true pre-checks before committing mutations
 * - Detects super-64 drawers, filter slots, read-only slots, and virtual/ghost/black-hole slots
 * - Preserves full ItemStack NBT and ForgeCaps serialization across writes and rollbacks
 */
final class ItemHandlerGuard {
  private ItemHandlerGuard() {}

  record InsertOutcome(boolean ok, int inserted, ItemStack remainder, boolean rolledBack) {}

  record ExtractOutcome(boolean ok, ItemStack extracted, boolean rolledBack) {}

  /** Strict stack equality including item, count, custom NBT tag, and serialized ForgeCaps. */
  static boolean exactEqual(ItemStack a, ItemStack b) {
    if (a == b) return true;
    boolean aEmpty = a == null || a.m_41619_();
    boolean bEmpty = b == null || b.m_41619_();
    if (aEmpty || bEmpty) return aEmpty == bEmpty;
    return ItemStack.m_41728_(a, b)
        && a.m_41739_(new CompoundTag()).equals(b.m_41739_(new CompoundTag()));
  }

  /**
   * Simulates whether a SlotItemHandler backed by an IItemHandler can safely transition from
   * {@code current} to {@code desired} without violating filter rules, read-only rules, or slot limits.
   */
  static boolean canTransitionSimulated(
      IItemHandler handler, int slot, ItemStack current, ItemStack desired) {
    if (handler == null || slot < 0 || slot >= handler.getSlots()) return false;
    int limit = handler.getSlotLimit(slot);
    if (limit <= 0) return false;
    ItemStack cur = current == null ? ItemStack.f_41583_ : current;
    ItemStack dst = desired == null ? ItemStack.f_41583_ : desired;
    if (exactEqual(cur, dst)) return true;

    if (dst.m_41619_()) {
      if (cur.m_41619_()) return true;
      ItemStack simOut = handler.extractItem(slot, cur.m_41613_(), true);
      return exactEqual(cur, simOut);
    }

    if (dst.m_41613_() > limit || !handler.isItemValid(slot, dst.m_41777_())) {
      return false;
    }

    if (cur.m_41619_()) {
      ItemStack simRem = handler.insertItem(slot, dst.m_41777_(), true);
      return simRem.m_41619_();
    }

    if (ItemStack.m_150942_(cur, dst)) {
      int delta = dst.m_41613_() - cur.m_41613_();
      if (delta > 0) {
        ItemStack simRem = handler.insertItem(slot, dst.m_255036_(delta), true);
        return simRem.m_41619_();
      }
      int take = -delta;
      ItemStack simOut = handler.extractItem(slot, take, true);
      return !simOut.m_41619_()
          && simOut.m_41613_() == take
          && ItemStack.m_150942_(simOut, cur);
    }

    // Replacing an occupied slot with a different item requires full simulated extraction of old stack
    // plus validity of the new stack.
    ItemStack simOut = handler.extractItem(slot, cur.m_41613_(), true);
    return exactEqual(cur, simOut);
  }

  /**
   * Standard IItemHandler insert with simulate=true pre-check, post-write conservation check
   * (defeating virtual/black-hole/duping slots and supporting super-64 drawers), and rollback.
   */
  static InsertOutcome insertTransactional(
      IItemHandler handler, int slot, ItemStack stack, boolean allowPartial) {
    if (handler == null || stack == null || stack.m_41619_() || slot < 0 || slot >= handler.getSlots()) {
      return new InsertOutcome(false, 0, stack == null ? ItemStack.f_41583_ : stack.m_41777_(), false);
    }
    int limit = handler.getSlotLimit(slot);
    if (limit <= 0 || !handler.isItemValid(slot, stack.m_41777_())) {
      return new InsertOutcome(false, 0, stack.m_41777_(), false);
    }

    ItemStack before = handler.getStackInSlot(slot).m_41777_();
    int beforeCount = before.m_41619_() ? 0 : before.m_41613_();
    if (!before.m_41619_() && !ItemStack.m_150942_(before, stack)) {
      return new InsertOutcome(false, 0, stack.m_41777_(), false);
    }

    ItemStack simRem = handler.insertItem(slot, stack.m_41777_(), true);
    if (simRem.m_41613_() > stack.m_41613_()) {
      return new InsertOutcome(false, 0, stack.m_41777_(), false);
    }
    int simAccepted = stack.m_41613_() - simRem.m_41613_();
    if (simAccepted <= 0 || (!allowPartial && simAccepted < stack.m_41613_())) {
      return new InsertOutcome(false, 0, stack.m_41777_(), false);
    }
    if (!simRem.m_41619_() && !ItemStack.m_150942_(simRem, stack)) {
      return new InsertOutcome(false, 0, stack.m_41777_(), false);
    }

    ItemStack attempt = stack.m_255036_(simAccepted);
    ItemStack actualRem;
    try {
      actualRem = handler.insertItem(slot, attempt.m_41777_(), false);
    } catch (RuntimeException ex) {
      return new InsertOutcome(false, 0, stack.m_41777_(), false);
    }

    ItemStack after = handler.getStackInSlot(slot).m_41777_();
    int afterCount = after.m_41619_() ? 0 : after.m_41613_();
    int actualStoredDelta = afterCount - beforeCount;
    int actualClaimedAccepted = attempt.m_41613_() - actualRem.m_41613_();

    boolean remValid = actualRem.m_41619_() || (ItemStack.m_150942_(actualRem, stack) && actualRem.m_41613_() <= attempt.m_41613_());
    boolean afterValid = actualStoredDelta == 0 || (!after.m_41619_() && ItemStack.m_150942_(after, stack));
    boolean exactSatisfied = allowPartial || actualClaimedAccepted == stack.m_41613_();

    if (remValid && afterValid && actualClaimedAccepted > 0 && actualStoredDelta == actualClaimedAccepted && exactSatisfied) {
      int leftover = stack.m_41613_() - actualClaimedAccepted;
      return new InsertOutcome(true, actualClaimedAccepted,
          leftover > 0 ? stack.m_255036_(leftover) : ItemStack.f_41583_, false);
    }

    // Conservation mismatch (e.g. black-hole/virtual slot or unexpected partial failure): attempt exact rollback.
    boolean rolledBack = true;
    if (actualStoredDelta > 0) {
      try {
        ItemStack back = handler.extractItem(slot, actualStoredDelta, false);
        ItemStack postRollback = handler.getStackInSlot(slot).m_41777_();
        rolledBack = !back.m_41619_()
            && back.m_41613_() == actualStoredDelta
            && exactEqual(before, postRollback);
      } catch (RuntimeException ex) {
        rolledBack = false;
      }
    } else if (actualStoredDelta < 0) {
      rolledBack = false;
    }
    return new InsertOutcome(false, 0, stack.m_41777_(), rolledBack);
  }

  /**
   * Standard IItemHandler extract with simulate=true pre-check and before/after count verification
   * (defeating virtual/ghost/infinite slots that emit items without decrementing stored count).
   */
  static ExtractOutcome extractTransactional(IItemHandler handler, int slot, int amount) {
    if (handler == null || amount <= 0 || slot < 0 || slot >= handler.getSlots()) {
      return new ExtractOutcome(false, ItemStack.f_41583_, false);
    }
    ItemStack before = handler.getStackInSlot(slot).m_41777_();
    if (before.m_41619_()) {
      return new ExtractOutcome(false, ItemStack.f_41583_, false);
    }
    int want = Math.min(amount, before.m_41613_());
    ItemStack sim = handler.extractItem(slot, want, true);
    if (sim.m_41619_() || sim.m_41613_() <= 0 || sim.m_41613_() > want || !ItemStack.m_150942_(sim, before)) {
      return new ExtractOutcome(false, ItemStack.f_41583_, false);
    }
    ItemStack actual;
    try {
      actual = handler.extractItem(slot, sim.m_41613_(), false);
    } catch (RuntimeException ex) {
      return new ExtractOutcome(false, ItemStack.f_41583_, false);
    }
    ItemStack after = handler.getStackInSlot(slot).m_41777_();
    int beforeCount = before.m_41613_();
    int afterCount = after.m_41619_() ? 0 : after.m_41613_();
    int storedDelta = beforeCount - afterCount;

    if (!actual.m_41619_()
        && actual.m_41613_() > 0
        && actual.m_41613_() <= sim.m_41613_()
        && ItemStack.m_150942_(actual, before)
        && storedDelta == actual.m_41613_()) {
      return new ExtractOutcome(true, actual, false);
    }

    // Virtual/ghost slot (storedDelta == 0 while returning items) -> discard phantom stack, zero dupe!
    if (storedDelta == 0) {
      return new ExtractOutcome(false, ItemStack.f_41583_, true);
    }

    // Partial/mismatched real removal -> put back into slot if possible.
    boolean rolledBack = false;
    if (storedDelta > 0 && !actual.m_41619_()) {
      try {
        ItemStack putBack = before.m_255036_(storedDelta);
        ItemStack rem = handler.insertItem(slot, putBack, false);
        rolledBack = rem.m_41619_() && exactEqual(before, handler.getStackInSlot(slot));
      } catch (RuntimeException ignored) {
        rolledBack = false;
      }
    }
    return new ExtractOutcome(false, ItemStack.f_41583_, rolledBack);
  }
}
