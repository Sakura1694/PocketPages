package dev.pages;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** The dedicated server registers the same wire protocol without loading any of these views. */
@EventBusSubscriber(modid = "pocketpages", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ClientViews implements PageNetwork.Views {
  @SubscribeEvent
  public static void setup(FMLClientSetupEvent event) {
    installViews();
  }

  static void installViews() {
    PageNetwork.views = new ClientViews();
  }

  @Override
  public void prompt(PageFilter.Prompt message) {
    FilterScreens.prompt(message);
  }

  @Override
  public void offer(PageBindings.Offer message) {
    BindingScreen.enqueue(message);
  }

  @Override
  public void detail(Pages.Detail message) {
    Rails.receive(message);
  }

  @Override
  public void window(Pages.CreativeWindow message) {
    Client.applyWindow(message.cells());
  }
}
