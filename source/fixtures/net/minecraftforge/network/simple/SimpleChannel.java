package net.minecraftforge.network.simple;

public class SimpleChannel {
  public Object packet;

  public void sendToServer(Object packet) {
    this.packet = packet;
  }
}
