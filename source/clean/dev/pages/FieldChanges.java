package dev.pages;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.EditBox;

/** EditBox also calls the responder when only the caret moves. */
final class FieldChanges implements Consumer<String> {
  private String last;
  private final Runnable changed;

  FieldChanges(String initial, Runnable changed) {
    last = initial;
    this.changed = changed;
  }

  static void listen(EditBox box, Runnable changed) {
    box.m_94151_(new FieldChanges(box.m_94155_(), changed));
  }

  public void accept(String value) {
    if (!last.equals(value)) {
      last = value;
      changed.run();
    }
  }
}
