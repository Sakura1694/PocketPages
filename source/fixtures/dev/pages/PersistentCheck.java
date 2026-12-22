package dev.pages;

import static dev.pages.Regression.check;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;

final class PersistentCheck {
  static void run() {
    var add = new PlayerEdits.Request(1, PlayerEdits.Op.ADD, "minecraft:speed", 3, -1);
    var remove = new PlayerEdits.Request(2, PlayerEdits.Op.REMOVE, "minecraft:speed", 0, 0);
    var first = new ServerPlayer();
    check(PlayerEdits.effect(first, add).isEmpty());
    var p = new ServerPlayer();
    PersistentBuffs.restore(p);
    check(p.active.isEmpty());
    p.saved = first.saved.m_6426_();
    PersistentBuffs.restore(p);
    var speed = new MobEffect(false);
    check(p.active.get(speed).ticks() == -1 && p.active.get(speed).amp() == 2);
    PersistentBuffs.restore(p);
    check(p.timed == 1);
    p.active.clear();
    PersistentBuffs.restore(p);
    check(p.timed == 2);
    check(PlayerEdits.effect(p, remove).isEmpty());
    PersistentBuffs.restore(p);
    check(p.active.isEmpty());
    check(PlayerEdits.effect(p, add).isEmpty());
    p.active.clear();
    check(PlayerEdits.effect(p, remove).isEmpty());
    PersistentBuffs.restore(p);
    check(p.active.isEmpty());
    check(PlayerEdits.effect(p, add).isEmpty());
    check(
        PlayerEdits.effect(
                p, new PlayerEdits.Request(3, PlayerEdits.Op.ADD, "minecraft:speed", 1, 30))
            .isEmpty());
    check(p.active.get(speed).ticks() == 600);
    p.active.clear();
    check(
        PlayerEdits.effect(p, new PlayerEdits.Request(4, PlayerEdits.Op.ADD, "mod:instant", 1, -1))
            .isEmpty());
    PersistentBuffs.restore(p);
    check(p.active.isEmpty() && p.instant == 1);
    System.out.println(
        "PASS persistent panel Buff, player isolation, saved data copy, restore after clear, no"
            + " duplicate, cancel, timed and instant");
  }
}
