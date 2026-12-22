package dev.pages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

final class EffectPins {
  private final LinkedHashMap<String, Integer> ranks = new LinkedHashMap<>();

  EffectPins(List<? extends String> ids) {
    for (String id : ids) {
      this.ranks.putIfAbsent(id, this.ranks.size());
    }
  }

  boolean has(String id) {
    return this.ranks.containsKey(id);
  }

  List<String> toggled(String id) {
    List<String> result = new ArrayList<>(this.ranks.keySet());
    if (!result.remove(id)) {
      result.add(0, id);
    }

    return List.copyOf(result);
  }

  Comparator<Choices.Entry> order() {
    return Comparator.<Choices.Entry>comparingInt(
            e ->
                this.ranks.getOrDefault(
                    e.id(), this.ranks.size() + (e.id().startsWith("minecraft:") ? 0 : 1)))
        .thenComparing(Choices.Entry::name)
        .thenComparing(Choices.Entry::id);
  }
}
