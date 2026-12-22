package dev.pages;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/** Client-only whitelist UI. Network registration must not resolve a Screen subclass. */
final class FilterScreens {
  static void prompt(PageFilter.Prompt message) {
    if (Minecraft.m_91087_().f_91080_ instanceof AbstractContainerScreen) {
      Client.overlay(new ConfirmAdd(message.page(), message.itemId(), message.itemName()));
    }
  }

  static final class ConfirmAdd extends Screen {
    private final int page;
    private final String itemId;
    private final String itemName;
    private int x;
    private int y;

    ConfirmAdd(int page, String itemId, String itemName) {
      super(Client.text("物品白名单拦截"));
      this.page = page;
      this.itemId = itemId;
      this.itemName = itemName;
    }

    protected void m_7856_() {
      this.x = (this.f_96543_ - 236) / 2;
      this.y = (this.f_96544_ - 96) / 2;
      this.m_142416_(
          Button.m_253074_(
                  Client.text("加入白名单"),
                  b -> {
                    Pages.NET.sendToServer(
                        new PageFilter.Query(0, this.page, "add", List.of(this.itemId)));
                    this.m_7379_();
                  })
              .m_252987_(this.x + 14, this.y + 68, 98, 20)
              .m_253136_());
      this.m_142416_(
          Button.m_253074_(Client.text("取消"), b -> this.m_7379_())
              .m_252987_(this.x + 124, this.y + 68, 98, 20)
              .m_253136_());
    }

    public void m_88315_(GuiGraphics g, int mx, int my, float tick) {
      g.m_280262_();
      RenderSystem.clear(256, Minecraft.f_91002_);
      g.m_280168_().m_85836_();
      this.m_280273_(g);
      Ui.panel(g, this.x, this.y, 236, 96);
      g.m_280137_(
          this.f_96547_,
          "第 " + (this.page + 1) + " 页已限定物品白名单",
          this.f_96543_ / 2,
          this.y + 14,
          -13421773);
      g.m_280137_(
          this.f_96547_,
          this.f_96547_.m_92834_("是否将「" + this.itemName + "」加入白名单？", 216),
          this.f_96543_ / 2,
          this.y + 36,
          -14796150);
      super.m_88315_(g, mx, my, tick);
      g.m_280262_();
      g.m_280168_().m_85849_();
    }

    public boolean m_7043_() {
      return false;
    }

    public void m_7379_() {
      Client.dismiss(this);
    }
  }

  static final class Editor extends Screen {
    private static final int PANEL_W = 340;
    private static final int PANEL_H = 232;
    private static final int ROWS = 7;
    private static final int ROW_H = 19;
    private static int sequence;
    private final PageSettings parent;
    private final int page;
    private final List<ItemChoice> allItems = new ArrayList<>();
    private List<ItemChoice> filtered = List.of();
    private final LinkedHashSet<String> selected = new LinkedHashSet<>();
    private final Map<String, ItemChoice> byId = new HashMap<>();
    private int x;
    private int y;
    private int leftOffset = 0;
    private int rightOffset = 0;
    private int request = 0;
    private boolean saving = false;
    private long deadline = 0L;
    private String status = "正在读取白名单…";
    private EditBox queryBox;

    Editor(PageSettings parent, int page) {
      super(Client.text("第 " + (page + 1) + " 页 · 限定物品白名单"));
      this.parent = parent;
      this.page = page;
      this.buildRegistryCache();
    }

    private void buildRegistryCache() {
      for (var entry : RegistryItems.entries()) {
        String key = (entry.label() + " " + entry.id()).toLowerCase(Locale.ROOT);
        ItemChoice choice = new ItemChoice(entry.id(), entry.label(), key, entry.stack());
        allItems.add(choice);
        byId.put(entry.id(), choice);
      }
      this.filtered = this.allItems;
    }

    protected void m_7856_() {
      this.x = (this.f_96543_ - 340) / 2;
      this.y = (this.f_96544_ - 232) / 2;
      this.queryBox =
          (EditBox)
              this.m_142416_(
                  new EditBox(
                      this.f_96547_, this.x + 8, this.y + 24, 158, 16, Client.text("搜索物品")));
      this.queryBox.m_94199_(64);
      this.queryBox.m_257771_(Client.text("搜索名称或物品 ID"));
      this.queryBox.m_94151_(this::applyFilter);
      this.m_264313_(this.queryBox);
      this.m_142416_(
          Button.m_253074_(Client.text("导入本页物品"), b -> this.sendQuery("scan", List.of()))
              .m_252987_(this.x + 8, this.y + 206, 86, 18)
              .m_253136_());
      this.m_142416_(
          Button.m_253074_(
                  Client.text("清空"),
                  b -> {
                    this.selected.clear();
                    this.rightOffset = 0;
                    this.status = "已清空（保存后恢复允许所有物品）";
                  })
              .m_252987_(this.x + 98, this.y + 206, 46, 18)
              .m_253136_());
      this.m_142416_(
          Button.m_253074_(
                  Client.text("保存"),
                  b -> {
                    this.saving = true;
                    this.sendQuery("save", new ArrayList<>(this.selected));
                  })
              .m_252987_(this.x + 216, this.y + 206, 56, 18)
              .m_253136_());
      this.m_142416_(
          Button.m_253074_(Client.text("返回"), b -> this.m_7379_())
              .m_252987_(this.x + 276, this.y + 206, 56, 18)
              .m_253136_());
      if (this.request == 0 && this.deadline == 0L) {
        this.sendQuery("load", List.of());
      }
    }

    private void applyFilter(String q) {
      String s = q == null ? "" : q.strip().toLowerCase(Locale.ROOT);
      if (s.isEmpty()) {
        this.filtered = this.allItems;
      } else {
        List<ItemChoice> list = new ArrayList<>();

        for (ItemChoice c : this.allItems) {
          if (c.searchKey().contains(s) || Pinyin.matches(c.name(), c.id(), s)) {
            list.add(c);
          }
        }

        this.filtered = list;
      }

      this.leftOffset = 0;
    }

    private void sendQuery(String action, List<String> ids) {
      if (this.deadline == 0L) {
        this.request = ++sequence;
        this.deadline = Util.m_137550_() + 6000L;
        this.status =
            action.equals("scan") ? "正在扫描本页物品…" : (action.equals("save") ? "正在保存…" : "正在读取…");
        Pages.NET.sendToServer(new PageFilter.Query(this.request, this.page, action, ids));
      }
    }

    public void m_86600_() {
      if (this.queryBox != null) {
        this.queryBox.m_94120_();
      }

      if (this.deadline != 0L) {
        if (PageFilter.lastReply != null && PageFilter.lastReply.request() == this.request) {
          this.deadline = 0L;
          if (this.saving) {
            this.saving = false;
            this.m_7379_();
            return;
          }

          if (PageFilter.lastReply.scan()) {
            int before = this.selected.size();

            for (String id : PageFilter.lastReply.ids()) {
              if (this.selected.size() < 256) {
                this.selected.add(id);
              }
            }

            int added = this.selected.size() - before;
            this.status =
                PageFilter.lastReply.ids().isEmpty()
                    ? "本页当前为空，未导入物品"
                    : "已导入本页 " + PageFilter.lastReply.ids().size() + " 种物品（新增 " + added + " 种）";
          } else {
            this.selected.clear();
            this.selected.addAll(PageFilter.lastReply.ids());
            this.status =
                this.selected.isEmpty() ? "当前未限制（允许所有物品）" : "已限定 " + this.selected.size() + " 种物品";
          }
        } else if (Util.m_137550_() > this.deadline) {
          this.deadline = 0L;
          this.saving = false;
          this.status = "请求超时，请重试";
        }
      }
    }

    public boolean m_6050_(double mx, double my, double delta) {
      int step = -((int) Math.signum(delta));
      if (mx >= this.x + 8 && mx < this.x + 166 && my >= this.y + 44 && my < this.y + 44 + 133) {
        this.leftOffset =
            Math.max(0, Math.min(Math.max(0, this.filtered.size() - 7), this.leftOffset + step));
        return true;
      } else if (mx >= this.x + 174
          && mx < this.x + 332
          && my >= this.y + 44
          && my < this.y + 44 + 133) {
        this.rightOffset =
            Math.max(0, Math.min(Math.max(0, this.selected.size() - 7), this.rightOffset + step));
        return true;
      } else {
        return super.m_6050_(mx, my, delta);
      }
    }

    public boolean m_6375_(double mx, double my, int b) {
      if (b == 0 && my >= this.y + 44 && my < this.y + 44 + 133) {
        int row = (int) ((my - (this.y + 44)) / 19.0);
        if (mx >= this.x + 8 && mx < this.x + 166) {
          int idx = this.leftOffset + row;
          if (idx >= 0 && idx < this.filtered.size()) {
            String id = this.filtered.get(idx).id();
            if (this.selected.contains(id)) {
              this.selected.remove(id);
            } else if (this.selected.size() < 256) {
              this.selected.add(id);
            }

            this.status =
                this.selected.isEmpty() ? "未限制（允许所有物品）" : "已选 " + this.selected.size() + " 种物品";
            return true;
          }
        } else if (mx >= this.x + 174 && mx < this.x + 332) {
          int idx = this.rightOffset + row;
          List<String> selList = new ArrayList<>(this.selected);
          if (idx >= 0 && idx < selList.size()) {
            this.selected.remove(selList.get(idx));
            this.rightOffset =
                Math.max(0, Math.min(Math.max(0, this.selected.size() - 7), this.rightOffset));
            this.status =
                this.selected.isEmpty() ? "未限制（允许所有物品）" : "已选 " + this.selected.size() + " 种物品";
            return true;
          }
        }
      }

      return super.m_6375_(mx, my, b);
    }

    public void m_88315_(GuiGraphics g, int mx, int my, float tick) {
      this.m_280273_(g);
      Ui.panel(g, this.x, this.y, 340, 232);
      g.m_280614_(this.f_96547_, this.f_96539_, this.x + 8, this.y + 9, 3355443, false);
      g.m_280056_(
          this.f_96547_,
          "已限定 (" + this.selected.size() + ") · 点击移除",
          this.x + 174,
          this.y + 28,
          3355443,
          false);
      g.m_280509_(this.x + 7, this.y + 43, this.x + 167, this.y + 45 + 133, -13158601);
      g.m_280509_(this.x + 8, this.y + 44, this.x + 166, this.y + 44 + 133, -11184811);

      for (int i = 0; i < 7 && this.leftOffset + i < this.filtered.size(); i++) {
        ItemChoice c = this.filtered.get(this.leftOffset + i);
        int top = this.y + 44 + i * 19;
        boolean hover = mx >= this.x + 8 && mx < this.x + 166 && my >= top && my < top + 19;
        boolean picked = this.selected.contains(c.id());
        g.m_280509_(
            this.x + 8,
            top,
            this.x + 166,
            top + 19 - 1,
            picked ? -13804995 : (hover ? -7829368 : -9737365));
        g.m_280480_(c.icon(), this.x + 10, top + 1);
        g.m_280488_(
            this.f_96547_,
            this.f_96547_.m_92834_(c.name(), 132),
            this.x + 28,
            top + 5,
            picked ? -1441895 : -1);
      }

      g.m_280509_(this.x + 173, this.y + 43, this.x + 333, this.y + 45 + 133, -13158601);
      g.m_280509_(this.x + 174, this.y + 44, this.x + 332, this.y + 44 + 133, -11184811);
      List<String> selList = new ArrayList<>(this.selected);
      if (selList.isEmpty()) {
        g.m_280137_(this.f_96547_, "未限制（允许所有物品）", this.x + 253, this.y + 102, 13421772);
      } else {
        for (int i = 0; i < 7 && this.rightOffset + i < selList.size(); i++) {
          String id = selList.get(this.rightOffset + i);
          ItemChoice c = this.byId.get(id);
          int top = this.y + 44 + i * 19;
          boolean hover = mx >= this.x + 174 && mx < this.x + 332 && my >= top && my < top + 19;
          g.m_280509_(this.x + 174, top, this.x + 332, top + 19 - 1, hover ? -7583158 : -9737365);
          if (c != null) {
            g.m_280480_(c.icon(), this.x + 176, top + 1);
            g.m_280488_(
                this.f_96547_, this.f_96547_.m_92834_(c.name(), 132), this.x + 194, top + 5, -1);
          } else {
            g.m_280488_(this.f_96547_, this.f_96547_.m_92834_(id, 148), this.x + 178, top + 5, -1);
          }
        }
      }

      g.m_280056_(
          this.f_96547_,
          this.f_96547_.m_92834_(this.status, 324),
          this.x + 8,
          this.y + 186,
          2441572,
          false);
      super.m_88315_(g, mx, my, tick);
    }

    public boolean m_7043_() {
      return false;
    }

    public void m_7379_() {
      parent.back();
    }

    private record ItemChoice(String id, String name, String searchKey, ItemStack icon) {}
  }
}
