package dev.pages;

/** A positive decimal target, independent of the capacity of a single cell. */
final class StackSize {
  private StackSize() {}

  // More than any possible page directory can hold. Never silently truncate a pasted number.
  static long parse(String text) {
    if (text == null) return 0;
    long value = 0;
    for (int i = 0; i < text.length(); i++) {
      int digit = text.charAt(i) - '0';
      if (digit < 0 || digit > 9) return 0;
      if (value > (Long.MAX_VALUE - digit) / 10) value = Long.MAX_VALUE;
      else value = value * 10 + digit;
    }
    return value;
  }
}
