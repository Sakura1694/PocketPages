package dev.pages;

import static dev.pages.Regression.check;

import net.minecraft.client.gui.screens.Screen;

final class PanelCheck {
  static void run() {
    PageSettings settings = new PageSettings(null);
    PageDraft draft = new PageDraft(new Directory(10), 3);
    draft.rename("未保存");
    settings.draft = draft;
    for (int i = 0; i < 100; i++) {
      Screen editor = new Screen(null), confirmation = new Screen(null);
      settings.open(editor);
      settings.m_88315_(null, 0, 0, 0);
      settings.open(confirmation);
      settings.m_88315_(null, 0, 0, 0);
      settings.m_6375_(1, 1, 0);
      settings.m_86600_();
      settings.back();
      settings.m_88315_(null, 0, 0, 0);
      settings.m_6375_(1, 1, 0);
      settings.m_86600_();
      settings.back();
      check(
          editor.starts == 1
              && editor.ends == 1
              && editor.frames == 2
              && editor.clicks == 1
              && editor.ticks == 1);
      check(
          confirmation.frames == 1
              && confirmation.clicks == 1
              && confirmation.ends == 1
              && confirmation.ticks == 1);
      check(
          settings.draft == draft
              && settings.draft.current == 3
              && draft.entry().name().equals("未保存"));
    }
    Screen editor = new Screen(null), child = new Screen(null);
    settings.open(editor);
    settings.open(child);
    settings.m_7861_();
    check(editor.ends == 1 && child.ends == 1);
    System.out.println(
        "PASS 100 simulated modal cycles: active panel render, input, tick, close, draft retention"
            + " and teardown");
  }
}
