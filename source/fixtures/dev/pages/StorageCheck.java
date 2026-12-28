package dev.pages;

import static dev.pages.Regression.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public class StorageCheck {
  public static void main(String[] args) {
    ApiCheck.run();
    ConservationCheck.run();
    SettlementCheck.main(args);
    BoundaryCheck.main(args);
    ItemHandlerCheck.run();
    SearchCheck.run();
    PersistentCheck.run();
    ToolbarCheck.run();
    DepositCheck.run();
    ManualCheck.run();
    BindingCheck.run();
    PageSortCheck.run();
    SweepCheck.run();
    PanelCheck.run();
    MealCheck.run();
    EditorFlowCheck.run();
    QuantityCheck.run();
    ReleaseCheck.run();
    EndlessCheck.run();
    IntakeCheck.run();
    for (int page : new int[] {0, 1})
      for (int qty : new int[] {32, 64, 65, 100, 128}) {
        ServerPlayer p = new ServerPlayer();
        CompoundTag d = new CompoundTag();
        Storage.write(p, d, page, 9, new ItemStack(Math.min(64, qty)));
        if (qty > 64) add(d, "extra" + page, 9, old(qty - 64, "minecraft:stone"));
        CompoundTag unchanged = d.m_6426_();
        for (int n = 0; n < 20; n++)
          check(Storage.read(p, d, page, 9).m_41613_() == Math.min(qty, 64));
        check(unchanged.equals(d));
        var result = LegacyMigration.prepare(d, t -> 64);
        CompoundTag clean = result.data();
        check(!clean.m_128441_("extra" + page));
        int main = Storage.read(p, clean, page, 9).m_41613_();
        int recovered = restored(clean, 5, 64);
        check(main + recovered == qty);
        try {
          Storage.write(p, clean, page, 9, new ItemStack(65));
          throw new AssertionError("accepted oversized write");
        } catch (IllegalArgumentException expected) {
        }
        check(Storage.read(p, clean, page, 9).m_41613_() == main);
        for (int i = 0; i < 5; i++) {
          PageInventory.swap(p, clean, 1, 0);
          PageInventory.swap(p, clean, 0, 0);
          if (recovered > 0) {
            PageInventory.swap(p, clean, 5, 0);
            check(Storage.read(p, clean, 5, 9).m_41613_() == recovered);
            PageInventory.swap(p, clean, 0, 0);
          }
        }
        check(Storage.read(p, clean, page, 9).m_41613_() + restored(clean, 5, 64) == qty);
        int[] dropped = {0};
        PageInventory.dropSavedPages(clean, x -> false, x -> dropped[0] += x.m_41613_());
        check(dropped[0] + p.inv.m_8020_(9).m_41613_() == qty);
        PageInventory.dropSavedPages(
            clean,
            x -> false,
            x -> {
              throw new AssertionError("duplicate drop");
            });
        System.out.println(
            "PASS page="
                + page
                + " qty="
                + qty
                + " front="
                + main
                + " recovery="
                + recovered
                + " after="
                + (main + recovered));
      }
  }
}
