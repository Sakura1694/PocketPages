package dev.pages;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

final class ApiRuntime {
  static void requireServer(ServerPlayer p) {
    var server = p.m_20194_();
    if (server == null
        || !server.m_18695_()
        || !p.m_6084_()
        || p.m_5833_()
        || p.m_213877_()
        || server.m_6846_().m_11259_(p.m_20148_()) != p)
      throw new IllegalStateException(
          "PocketPages requires a live online player on the server thread");
  }

  static void sync(ServerPlayer p, CompoundTag data) {
    p.m_150109_().m_6596_();
    p.f_36096_.m_182423_();
    Organize.sync(p, data);
  }
}
