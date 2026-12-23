package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

final class ApiRuntime {
  static int syncs;

  static void requireServer(ServerPlayer p) {
    if (!p.m_6084_()) throw new IllegalStateException();
  }

  static void sync(ServerPlayer p, CompoundTag d) {
    syncs++;
  }
}
