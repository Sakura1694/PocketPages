package dev.pages;

import com.ibm.icu.text.Transliterator;
import java.util.*;
import java.util.regex.Pattern;

final class Pinyin {
  private record Sounds(String full, String initials, String alternate) {}

  private static final Pattern PIN = Pattern.compile("[a-zü ']+");
  private static final Pattern COLOR = Pattern.compile("§.");
  private static final Map<String, Sounds> cache =
      new LinkedHashMap<>(128, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, Sounds> e) {
          return size() > 4096;
        }
      };

  static void warm() {
    Han.roman.getID();
  }

  private static String romanize(String name) {
    return Han.roman.transliterate(
        name.replace("钻石", " zuan shi ")
            .replace("重生", " chong sheng ")
            .replace("长矛", " chang mao ")
            .replace("长剑", " chang jian ")
            .replace("音乐", " yin yue "));
  }

  private static Sounds encode(String name) {
    String text = romanize(name.replace("地", " di "));
    StringBuilder initials = new StringBuilder(), full = new StringBuilder();
    for (String word : text.split("[^a-z0-9]+"))
      if (!word.isEmpty()) {
        initials.append(word.charAt(0));
        full.append(word);
      }
    String alternate = name.contains("地") ? romanize(name).replaceAll("[^a-z0-9]+", "") : "";
    return new Sounds(full.toString(), initials.toString(), alternate);
  }

  private static final class Han {
    static final Transliterator roman = Transliterator.getInstance("Han-Latin; Latin-ASCII; Lower");
  }

  static final int MISS = Integer.MAX_VALUE;

  private static int score(String text, String q, int exact, int prefix, int part) {
    if (q.isEmpty()) return MISS;
    int at = text.indexOf(q);
    if (at < 0) return MISS;
    if (text.length() == q.length()) return exact * 100000;
    return (at == 0 ? prefix : part) * 100000 + Math.min(text.length(), 99999);
  }

  static int rank(String name, String id, String query) {
    String q = query.strip().toLowerCase(Locale.ROOT);
    if (q.isEmpty()) return 0;
    String clean = COLOR.matcher(name).replaceAll("").strip().toLowerCase(Locale.ROOT);
    int best = Math.min(score(clean, q, 0, 4, 7), score(id.toLowerCase(Locale.ROOT), q, 1, 10, 11));
    if (best <= 100000
        || !PIN.matcher(q).matches()
        || clean.codePoints().noneMatch(Character::isIdeographic)) return best;
    String key = q.replace(" ", "").replace("'", "").replace('ü', 'u').replace('v', 'u');
    var sounds = cache.computeIfAbsent(clean, Pinyin::encode);
    best = Math.min(best, score(sounds.full, key, 2, 5, 8));
    best = Math.min(best, score(sounds.initials, key, 3, 6, 9));
    return Math.min(best, score(sounds.alternate, key, 2, 5, 8));
  }

  static boolean matches(String name, String id, String q) {
    return rank(name, id, q) != MISS;
  }

  static int relevance(String name, String localized, String id, String q) {
    int score = rank(name, id, q);
    return localized.equals(name) ? score : Math.min(score, rank(localized, id, q));
  }
}
