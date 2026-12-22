package net.minecraft.client.gui.components;

import java.util.function.Consumer;

public class EditBox extends AbstractWidget {
  public int keyCount;

  public boolean m_7933_(int key, int scan, int mods) {
    keyCount++;
    return false;
  }

  String current = "";
  Consumer<String> change;

  public void m_94151_(Consumer<String> change) {
    this.change = change;
  }

  public void m_94144_(String s) {
    current = s;
    m_94201_();
  }

  public String m_94155_() {
    return current;
  }

  public void m_94201_() {
    if (change != null) change.accept(current);
  }

  public void m_94208_(int index) {}

  public void m_94186_(boolean on) {}

  public void m_94120_() {}
}
