package dev.pages;

import java.util.Comparator;
import java.util.Set;

final class ChoiceOrder {
  static int enchant(boolean applicable, boolean compatible, boolean existing) {
    if (applicable) return compatible || existing ? 0 : 1;
    return existing ? 2 : 3;
  }

  static int attribute(boolean supported, int existingSlots, int naturalSlots, int part) {
    if (!supported) return 4;
    int bit = 1 << part;
    if ((existingSlots & bit) != 0) return 0;
    if ((naturalSlots & bit) != 0) return 1;
    if ((existingSlots | naturalSlots) != 0) return 2;
    return 3;
  }

  static Comparator<Choices.Entry> effects(Set<String> beneficial, EffectPins pins) {
    return Comparator.<Choices.Entry>comparingInt(e -> beneficial.contains(e.id()) ? 0 : 1)
        .thenComparing(pins.order());
  }
}
