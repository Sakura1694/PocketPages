package dev.pages;

import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
    modid = "pocketpages",
    value = {Dist.CLIENT},
    bus = Bus.MOD)
public class Keys {
  static final KeyMapping SORT = mouse("整理指向区域", KeyModifier.NONE, 2);
  static final KeyMapping ALL = mouse("整理全部背包页", KeyModifier.SHIFT, 2);
  static final KeyMapping FIND =
      new KeyMapping(
          "搜索背包", KeyConflictContext.GUI, KeyModifier.CONTROL, Type.KEYSYM, 70, "Pocket Pages");

  static final KeyMapping EDIT = alt("切换物品编辑", 77),
      HUB = alt("工具与设置", 80),
      EXPAND = alt("展开分页背包", 88);

  static KeyMapping alt(String name, int code) {
    return new KeyMapping(
        name, KeyConflictContext.GUI, KeyModifier.ALT, Type.KEYSYM, code, "Pocket Pages");
  }

  static KeyMapping mouse(String label, KeyModifier mod, int button) {
    return new KeyMapping(label, KeyConflictContext.GUI, mod, Type.MOUSE, button, "Pocket Pages");
  }

  @SubscribeEvent
  public static void register(RegisterKeyMappingsEvent e) {
    for (KeyMapping key : new KeyMapping[] {SORT, ALL, FIND, EDIT, HUB, EXPAND}) {
      e.register(key);
    }
  }
}
