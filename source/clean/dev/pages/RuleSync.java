package dev.pages;

import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.PacketDistributor;

/** The rules tag is replaced on save and undo. Avoid transmitting it on every inventory change. */
final class RuleSync {
  private static final WeakHashMap<ServerPlayer, RuleSync> players = new WeakHashMap<>();
  private Object source;
  private CategoryRules rules = CategoryRules.DEFAULT;
  private boolean sent;

  private static RuleSync current(ServerPlayer p, CompoundTag d) {
    RuleSync state = players.computeIfAbsent(p, ignored -> new RuleSync());
    Object tag = d.m_128423_(CategoryRules.KEY);
    if (tag != state.source) {
      state.rules = CategoryRules.load(d);
      state.source = tag;
      state.sent = false;
    }
    return state;
  }

  static CategoryRules get(ServerPlayer p, CompoundTag d) {
    return current(p, d).rules;
  }

  static void send(ServerPlayer p, CompoundTag d) {
    RuleSync state = current(p, d);
    if (!state.sent) {
      Pages.NET.send(PacketDistributor.PLAYER.with(() -> p), state.rules);
      state.sent = true;
    }
  }
}
