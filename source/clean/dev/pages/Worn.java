package dev.pages;

import java.util.HashSet;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.registries.ForgeRegistries;

final class Worn {
  private static final UUID ID = UUID.fromString("fa44f9d1-d73f-4284-94db-9f5317bb45a9");
  private static final Map<ServerPlayer, Set<String>> previous = new WeakHashMap<>();

  static double bonus(ServerPlayer p, Attribute a) {
    if (!p.m_21204_().m_22154_(a, ID)) {
      return 0.0;
    } else {
      AttributeInstance live = p.m_21051_(a);
      return live != null && live.m_22111_(ID) != null ? live.m_22111_(ID).m_22218_() : 0.0;
    }
  }

  static void tick(PlayerTickEvent e) {
    if (e.phase == Phase.END
        && e.player instanceof ServerPlayer p
        && p.m_6084_()
        && p.f_19797_ % 5 == 0) {
      refresh(p);
    }
  }

  static void refresh(ServerPlayer p) {
    WearTotals totals = new WearTotals();
    WearSources.visit(
        p,
        s -> {
          if (s != null && !s.m_41619_()) {
            CompoundTag values = s.m_41737_("PocketWear");
            if (values != null && totals.first(s)) {
              for (String key : values.m_128431_()) {
                totals.add(key, values.m_128459_(key));
              }
            }
          }
        });
    Set<String> old = previous.get(p);
    if (old == null) {
      old = new HashSet<>();

      for (Entry<ResourceKey<Attribute>, Attribute> entry :
          ForgeRegistries.ATTRIBUTES.getEntries()) {
        Attribute a = entry.getValue();
        if (p.m_21204_().m_22171_(a) && p.m_21204_().m_22154_(a, ID)) {
          old.add(entry.getKey().m_135782_().toString());
        }
      }
    }

    totals.reconcile(
        old,
        (key, amount) -> {
          ResourceLocation id = ResourceLocation.m_135820_(key);
          Attribute attribute =
              id == null ? null : (Attribute) ForgeRegistries.ATTRIBUTES.getValue(id);
          if (attribute != null && p.m_21204_().m_22171_(attribute)) {
            AttributeInstance value = p.m_21051_(attribute);
            if (value != null) {
              AttributeModifier modifier = value.m_22111_(ID);
              if (modifier == null || modifier.m_22218_() != amount) {
                if (modifier != null) {
                  value.m_22120_(ID);
                }

                if (amount != 0.0) {
                  value.m_22118_(
                      new AttributeModifier(ID, "Pocket Pages worn", amount, Operation.ADDITION));
                }

                if (attribute == Attributes.f_22276_ && p.m_21223_() > p.m_21233_()) {
                  p.m_21153_(p.m_21233_());
                }
              }
            }
          }
        });
    previous.put(p, Set.copyOf(totals.sums.keySet()));
  }
}
