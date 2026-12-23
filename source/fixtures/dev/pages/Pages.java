package dev.pages;

import net.minecraft.world.item.ItemStack;

final class Pages {
  static boolean canNavigate(net.minecraft.server.level.ServerPlayer p, double id) {
    return true;
  }

  static int rows = 3;
  static int mode, revision, SIZE = 5;
  static boolean cheats;

  record Hit(int page, int slot, String count, String id, String name, String translation) {}

  record Preview() {}

  static Preview[] preview = new Preview[20];
  static int shown;
  static int firstRow;
  static Receipt receipt;

  record Move(int token, int container, int source, int first, int slot, int check, int dest) {}

  record Detail(int menu, int page, int cell, int token, ItemStack item, String count) {}

  record Receipt(int token, String error) {}

  static EditSession.Reply lastReply;
  static final net.minecraftforge.network.simple.SimpleChannel NET =
      new net.minecraftforge.network.simple.SimpleChannel();

  record Action(
      String op,
      int slot,
      int check,
      String key,
      double value,
      int equipment,
      int token,
      int menuId,
      int source) {
    Action(String op, int slot, int check, String key, double value, int equipment) {
      this(op, slot, check, key, value, equipment, 0, 0, -1);
    }
  }

  static int fingerprint(ItemStack item) {
    return item.m_41613_();
  }
}
