package net.minecraft.client;

public final class Minecraft {
  public net.minecraft.client.player.LocalPlayer f_91074_ =
      new net.minecraft.client.player.LocalPlayer();

  public static Minecraft current;

  public static Minecraft m_91087_() {
    if (current != null) return current;
    return new Minecraft();
  }
}
