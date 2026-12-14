package dev.pages;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "pocketpages", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public class Keys {
    static KeyMapping mouse(String label, KeyModifier mod, int button) {
        return new KeyMapping(label, KeyConflictContext.GUI, mod, InputConstants.Type.MOUSE, button, "Pocket Pages");
    }

    static final KeyMapping SORT = mouse("整理指向区域", KeyModifier.NONE, 2);
    static final KeyMapping ALL = mouse("整理全部背包页", KeyModifier.SHIFT, 2);
    static final KeyMapping FIND = new KeyMapping("搜索背包", KeyConflictContext.GUI, KeyModifier.CONTROL, InputConstants.Type.KEYSYM, 70, "Pocket Pages");

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent e) {
        for (KeyMapping key : new KeyMapping[] { SORT, ALL, FIND }) {
            e.register(key);
        }
    }
}
