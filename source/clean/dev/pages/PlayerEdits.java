package dev.pages;

import java.util.ArrayList;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

final class PlayerEdits {
  static final String LIFE = "pocketpages:current_health";
  static PlayerEdits.Reply reply;

  static void register() {
    Pages.NET
        .messageBuilder(PlayerEdits.Request.class, 10, NetworkDirection.PLAY_TO_SERVER)
        .encoder(
            (r, b) -> {
              b.writeInt(r.token);
              b.m_130068_(r.op);
              b.m_130072_(r.key, 256);
              b.writeDouble(r.value);
              b.writeInt(r.seconds);
            })
        .decoder(
            b ->
                new PlayerEdits.Request(
                    b.readInt(),
                    (PlayerEdits.Op) b.m_130066_(PlayerEdits.Op.class),
                    b.m_130136_(256),
                    b.readDouble(),
                    b.readInt()))
        .consumerMainThread((r, ctx) -> handle(((Context) ctx.get()).getSender(), r))
        .add();
    Pages.NET
        .messageBuilder(PlayerEdits.Reply.class, 11, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              b.writeInt(r.token);
              b.m_130072_(r.error, 128);
              b.m_236828_(
                  r.values,
                  (buf, v) -> {
                    buf.m_130072_(v.key, 256);
                    buf.writeDouble(v.base)
                        .writeDouble(v.effective)
                        .writeDouble(v.normal)
                        .writeDouble(v.low)
                        .writeDouble(v.high)
                        .writeDouble(v.worn);
                  });
            })
        .decoder(
            b ->
                new PlayerEdits.Reply(
                    b.readInt(),
                    b.m_130136_(128),
                    b.m_236845_(
                        buf ->
                            new PlayerEdits.Stat(
                                buf.m_130136_(256),
                                buf.readDouble(),
                                buf.readDouble(),
                                buf.readDouble(),
                                buf.readDouble(),
                                buf.readDouble(),
                                buf.readDouble()))))
        .consumerMainThread((r, ctx) -> reply = r)
        .add();
  }

  static PlayerEdits.Stat inspect(ServerPlayer p, String key, Attribute a) {
    AttributeSupplier defaults = DefaultAttributes.m_22297_(EntityType.f_20532_);
    AttributeMap map = p.m_21204_();
    double normal = defaults.m_22258_(a) ? defaults.m_22253_(a) : a.m_22082_();
    double low = a instanceof RangedAttribute range ? range.m_147361_() : -Double.MAX_VALUE;
    double high = a instanceof RangedAttribute rangex ? rangex.m_147362_() : Double.MAX_VALUE;
    if (a == Attributes.f_22276_) {
      low = Math.max(1.0, low);
    }

    return new PlayerEdits.Stat(
        key, map.m_22185_(a), map.m_22181_(a), normal, low, high, Worn.bonus(p, a));
  }

  static List<PlayerEdits.Stat> stats(ServerPlayer p) {
    List<PlayerEdits.Stat> values = new ArrayList<>();
    values.add(
        new PlayerEdits.Stat(
            "pocketpages:current_health",
            p.m_21223_(),
            p.m_21223_(),
            p.m_21233_(),
            1.0,
            p.m_21233_(),
            0.0));

    for (Entry<ResourceKey<Attribute>, Attribute> entry : ForgeRegistries.ATTRIBUTES.getEntries()) {
      Attribute a = entry.getValue();
      String key = entry.getKey().m_135782_().toString();
      if (key.length() <= 256 && p.m_21204_().m_22171_(a)) {
        values.add(inspect(p, key, a));
      }
    }

    return values;
  }

  static void handle(ServerPlayer p, PlayerEdits.Request r) {
    if (p != null) {
      boolean allowed =
          p.m_6084_()
              && !p.m_5833_()
              && Pages.canNavigate(p, p.f_36096_.f_38840_)
              && p.f_36096_.m_142621_().m_41619_();
      boolean stat = r.op != PlayerEdits.Op.ADD && r.op != PlayerEdits.Op.REMOVE;
      if (allowed && stat) {
        Worn.refresh(p);
      }

      String error =
          !Pages.editing(p)
              ? "请先在配置中开启作弊"
              : (!allowed
                  ? "请先放下物品并打开个人背包"
                  : (r.op == PlayerEdits.Op.LIST ? "" : (stat ? attribute(p, r) : effect(p, r))));
      Pages.NET.send(
          PacketDistributor.PLAYER.with(() -> p),
          new PlayerEdits.Reply(r.token, error, stat && allowed ? stats(p) : List.of()));
    }
  }

  static String attribute(ServerPlayer p, PlayerEdits.Request r) {
    boolean reset = r.op == PlayerEdits.Op.RESET;
    if (r.key.equals("pocketpages:current_health")) {
      double n = reset ? p.m_21233_() : r.value;
      if (!PlayerRules.inRange(n, 1.0, p.m_21233_())) {
        return "生命值超出当前范围";
      } else {
        p.m_21153_((float) n);
        return "";
      }
    } else {
      ResourceLocation id = ResourceLocation.m_135820_(r.key);
      Attribute a = id == null ? null : (Attribute) ForgeRegistries.ATTRIBUTES.getValue(id);
      if (a != null && p.m_21204_().m_22171_(a)) {
        PlayerEdits.Stat stat = inspect(p, r.key, a);
        double n = reset ? stat.normal : r.value;
        if (PlayerRules.inRange(n, stat.low, stat.high) && a.m_6740_(n) == n) {
          AttributeInstance instance = p.m_21051_(a);
          if (instance == null) {
            return "无法编辑此属性";
          } else {
            instance.m_22100_(n);
            if (a == Attributes.f_22276_ && p.m_21223_() > p.m_21233_()) {
              p.m_21153_(p.m_21233_());
            }

            return "";
          }
        } else {
          return "数值超出属性范围";
        }
      } else {
        return "人物没有此属性";
      }
    }
  }

  static String effect(ServerPlayer p, PlayerEdits.Request r) {
    ResourceLocation id = ResourceLocation.m_135820_(r.key);
    MobEffect effect = id == null ? null : (MobEffect) ForgeRegistries.MOB_EFFECTS.getValue(id);
    if (effect == null) {
      return "未知效果";
    } else if (r.op == PlayerEdits.Op.REMOVE) {
      boolean saved = PersistentBuffs.set(p, id.toString(), -1);
      return p.m_21195_(effect) || saved ? "" : "效果已结束或无法移除";
    } else {
      boolean instant = effect.m_8093_();
      if (!PlayerRules.level(r.value, instant)) {
        return "等级超出范围";
      } else {
        int amp = (int) r.value - 1;
        if (!instant && !PlayerRules.duration(r.seconds)) {
          return "请检查持续时间";
        } else {
          MobEffectInstance next =
              new MobEffectInstance(effect, instant ? 1 : PlayerRules.ticks(r.seconds), amp);
          if (!p.m_7301_(next)) {
            return "当前无法获得该效果";
          } else {
            if (instant) {
              effect.m_19461_(p, p, p, amp, 1.0);
            } else if (p.m_21023_(effect)) {
              p.m_147215_(next, p);
              if (p.m_21124_(effect) != next) {
                return "未能更新效果";
              }
            } else if (!p.m_147207_(next, p)) {
              return "未能添加效果";
            }
            PersistentBuffs.set(p, id.toString(), !instant && r.seconds == -1 ? amp : -1);

            return "";
          }
        }
      }
    }
  }

  static enum Op {
    LIST,
    SET,
    RESET,
    ADD,
    REMOVE;
  }

  record Reply(int token, String error, List<PlayerEdits.Stat> values) {}

  record Request(int token, PlayerEdits.Op op, String key, double value, int seconds) {}

  record Stat(
      String key,
      double base,
      double effective,
      double normal,
      double low,
      double high,
      double worn) {}
}
