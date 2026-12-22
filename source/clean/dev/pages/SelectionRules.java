package dev.pages;

import java.util.BitSet;

final class SelectionRules {
  static final int BOX = 256;
  static final int MAX_BOX_SLOTS = 512;

  static boolean valid(int[] ids, int checks, int end, boolean destroy) {
    if (ids.length != 0 && ids.length == checks && ids.length <= 512) {
      boolean box = ids[0] >= 256;
      BitSet seen = new BitSet();

      for (int id : ids) {
        if (id < 0 || id >= 804 || seen.get(id) || box != id >= 256) {
          return false;
        }

        if (!box && id >= end) {
          return false;
        }

        seen.set(id);
      }

      return true;
    } else {
      return false;
    }
  }
}
