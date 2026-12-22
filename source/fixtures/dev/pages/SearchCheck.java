package dev.pages;

import static dev.pages.Regression.check;

import java.util.List;
import net.minecraft.client.gui.components.EditBox;

final class SearchCheck {
  static void run() {
    var screen = new Tools.Search(null);
    screen.query = new EditBox();
    check(!screen.captures(71));
    screen.focused = screen.query;
    for (int key = 65; key <= 90; key++) check(screen.captures(key));
    check(screen.captures(259) && !screen.captures(256) && !screen.captures(258));
    var press =
        new net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre(screen, 71, 0, 0) {
          public boolean isCancelable() {
            return true;
          }
        };
    var release =
        new net.minecraftforge.client.event.ScreenEvent.KeyReleased.Pre(screen, 71, 0, 0) {
          public boolean isCancelable() {
            return true;
          }
        };
    Tools.textKey(press);
    Tools.textRelease(release);
    check(press.isCanceled() && release.isCanceled() && screen.query.keyCount == 1);
    var heart = new Pages.Hit(1, 9, "1", "test:heart", "大地之心", "test.heart");
    var piece = new Pages.Hit(0, 9, "1", "test:shard", "大地之心碎片", "test.shard");
    var hits = List.of(piece, heart);
    for (var q : List.of("大地之心", "dadi", "zhixin", "dadizhixin", "Da Di Zhi Xin", "ddzx"))
      check(Tools.Search.sorted(hits, q).equals(List.of(heart, piece)));
    check(Tools.Search.sorted(hits, "").equals(hits));
    check(Tools.Search.sorted(hits, "test:shard").equals(List.of(piece)));
    check(Pinyin.relevance("Heart", "大地之心", "test:heart", "dadi") < Pinyin.MISS);
    check(Pinyin.matches("地图", "test:map", "ditu"));
    System.out.println(
        "PASS focused search A-Z including G, ESC and Tab, Pinyin dadi, zhixin, full and initials,"
            + " localized text, exact above fragment");
  }
}
