package dev.pages;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;

final class VerifiedWrites {
  static <T> boolean commit(
      List<T> desired,
      IntFunction<T> read,
      BiConsumer<Integer, T> write,
      UnaryOperator<T> copy,
      BiPredicate<T, T> same) {
    ArrayList<T> previous = new ArrayList<>(desired.size());

    for (int i = 0; i < desired.size(); i++) {
      previous.add(copy.apply(read.apply(i)));
    }

    try {
      for (int i = 0; i < desired.size(); i++) {
        if (!same.test(previous.get(i), desired.get(i))) {
          write.accept(i, copy.apply(desired.get(i)));
        }
      }

      if (matches(desired, read, same)) {
        return true;
      }
    } catch (RuntimeException var9) {
    }

    for (int ix = previous.size() - 1; ix >= 0; ix--) {
      try {
        if (!same.test(previous.get(ix), read.apply(ix))) {
          write.accept(ix, copy.apply(previous.get(ix)));
        }
      } catch (RuntimeException var8) {
      }
    }

    if (!matches(previous, read, same)) {
      throw new IllegalStateException("Container rejected rollback");
    } else {
      return false;
    }
  }

  private static <T> boolean matches(List<T> items, IntFunction<T> read, BiPredicate<T, T> same) {
    for (int i = 0; i < items.size(); i++) {
      if (!same.test(items.get(i), read.apply(i))) {
        return false;
      }
    }

    return true;
  }
}
