package dev.pages;

import static dev.pages.Regression.check;
import io.netty.buffer.Unpooled;
import java.lang.ref.WeakReference;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class BoundaryCheck {
  public static void main(String[] args) {
    List<String> errors = new ArrayList<>();
    var d = new CompoundTag();
    d.m_128405_("pages", 2);
    var orphan = new CompoundTag();
    orphan.m_128365_("9", new ItemStack(29).m_41739_(new CompoundTag()));
    d.m_128365_("p7", orphan);
    for (boolean all : new boolean[]{false, true}) {
      if (Layout.candidates(d, all).contains(7)) errors.add("orphan used by " + (all ? "sort" : "find"));
    }
    check(Layout.used(d).contains(7));  // still available to recovery/shrink checks
    d.m_128365_("p99999999999999999999", orphan.m_6426_());
    try {
      Layout.candidates(d, true);
      check(d.m_128469_("p99999999999999999999").equals(orphan));
    } catch (NumberFormatException e) {
      errors.add("wide key threw " + e);
    }
    for (String name : List.of("中".repeat(128), "a".repeat(129), "a".repeat(127) + "🔒", "箱🔒".repeat(200))) {
      var b = new FriendlyByteBuf(Unpooled.buffer());
      try {
        var prompt = new PageFilter.Prompt(0, "minecraft:stone", name);
        b.m_130072_(prompt.itemName(), 128);
        String value = b.m_130136_(128);
        check(value.length() <= 128 && name.startsWith(value) && !value.isEmpty());
        check(name.length() > 128 || value.equals(name));
      } catch (io.netty.handler.codec.EncoderException problem) {
        errors.add("display name rejected length " + name.length());
      } finally {
        b.release();
      }
    }
    for (int count : new int[]{17,65,127}) {
      var p = new ServerPlayer();
      var data = new CompoundTag();
      var a = new Slot(0); var b = new Slot(0);
      b.f_40219_ = 1;
      a.reject = true;
      var grid = new BoxGrid(List.of(a,b));
      p.inv.m_6836_(9, new ItemStack(count));
      var clip = new Operations.Clip(true, 0, new int[]{9}, List.of(new ItemStack(count)), new WeakReference<>(p.f_36096_));
      String result = Operations.place(p, data, clip, 0, -2, grid);
      int left = p.inv.m_8020_(9).m_41613_();
      if (left != count || result.isEmpty() || !a.stack.m_41619_() || !b.stack.m_41619_())
        errors.add("rejected destination " + count + " -> " + left + " " + result);
    }
    if (!errors.isEmpty()) throw new AssertionError(errors);
    System.out.println("PASS orphan/overflow keys, UTF-16 prompt boundaries, refused deposit incl. 65/127");
  }
}
