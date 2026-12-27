package dev.pages;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

final class PageFilter {
  static final int MAX_ITEMS = 256;
  static PageFilter.Reply lastReply;

  static void register() {
    Pages.NET
        .messageBuilder(PageBindings.Offer.class, 22, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (a, b) -> {
              b.writeInt(a.menu()).writeInt(a.page());
              b.m_236828_(
                  a.choices(),
                  (buf, c) -> {
                    buf.m_130072_(c.id(), 200);
                    buf.writeInt(c.previous());
                    buf.m_130055_(c.sample());
                  });
            })
        .decoder(
            b ->
                new PageBindings.Offer(
                    b.readInt(),
                    b.readInt(),
                    b.m_236845_(
                        buf ->
                            new PageBindings.Choice(
                                buf.m_130136_(200), buf.readInt(), buf.m_130267_()))))
        .consumerMainThread((a, c) -> PageNetwork.views.offer(a))
        .add();
    Pages.NET
        .messageBuilder(PageFilter.Query.class, 18, NetworkDirection.PLAY_TO_SERVER)
        .encoder(
            (a, b) -> {
              b.writeInt(a.request);
              b.writeInt(a.page);
              b.m_130072_(a.action, 16);
              b.m_236828_(a.ids, (buf, s) -> buf.m_130072_(s, 200));
            })
        .decoder(
            b ->
                new PageFilter.Query(
                    b.readInt(),
                    b.readInt(),
                    b.m_130136_(16),
                    b.m_236845_(buf -> buf.m_130136_(200))))
        .consumerMainThread((a, c) -> handleQuery(((Context) c.get()).getSender(), a))
        .add();
    Pages.NET
        .messageBuilder(PageFilter.Reply.class, 19, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (a, b) -> {
              b.writeInt(a.request).writeInt(a.page).writeBoolean(a.scan);
              b.m_236828_(a.ids, (buf, s) -> buf.m_130072_(s, 128));
            })
        .decoder(
            b ->
                new PageFilter.Reply(
                    b.readInt(),
                    b.readInt(),
                    b.readBoolean(),
                    b.m_236845_(buf -> buf.m_130136_(128))))
        .consumerMainThread((a, c) -> lastReply = a)
        .add();
    Pages.NET
        .messageBuilder(PageFilter.Prompt.class, 20, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (a, b) -> {
              b.writeInt(a.page);
              b.m_130072_(a.itemId, 128);
              b.m_130072_(a.itemName, 128);
            })
        .decoder(b -> new PageFilter.Prompt(b.readInt(), b.m_130136_(128), b.m_130136_(128)))
        .consumerMainThread((a, c) -> PageNetwork.views.prompt(a))
        .add();
  }

  static void promptAdd(ServerPlayer p, int page, ItemStack stack) {
    if (p != null && stack != null && !stack.m_41619_()) {
      String id = keyOf(stack);
      if (!id.isEmpty() && id.length() <= 128) {
        Pages.NET.send(
            PacketDistributor.PLAYER.with(() -> p),
            new PageFilter.Prompt(page, id, stack.m_41786_().getString()));
      }
    }
  }

  static String keyOf(ItemStack stack) {
    if (stack != null && !stack.m_41619_()) {
      ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.m_41720_());
      return id == null ? "" : id.toString();
    } else {
      return "";
    }
  }

  static List<String> getList(CompoundTag d, int page) {
    String key = "allow" + page;
    if (!d.m_128425_(key, 9)) {
      return List.of();
    } else {
      ListTag tag = d.m_128437_(key, 8);
      List<String> out = new ArrayList<>(tag.size());

      for (int i = 0; i < tag.size(); i++) {
        String s = tag.m_128778_(i);
        if (!s.isEmpty()) {
          out.add(s);
        }
      }

      return out;
    }
  }

  static void setList(CompoundTag d, int page, List<String> ids) {
    String key = "allow" + page;
    LinkedHashSet<String> clean = new LinkedHashSet<>();

    for (String id : ids) {
      if (id.length() > 128) continue;
      if (clean.size() >= 256) {
        break;
      }

      ResourceLocation rl = ResourceLocation.m_135820_(id);
      if (rl != null && ForgeRegistries.ITEMS.containsKey(rl)) {
        clean.add(rl.toString());
      }
    }

    if (clean.isEmpty()) {
      d.m_128473_(key);
    } else {
      ListTag tag = new ListTag();

      for (String s : clean) {
        tag.add(StringTag.m_129297_(s));
      }

      d.m_128365_(key, tag);
    }

    boolean any = false;

    for (String k : d.m_128431_()) {
      if (k.startsWith("allow") && d.m_128425_(k, 9) && !d.m_128437_(k, 8).isEmpty()) {
        any = true;
        break;
      }
    }

    d.m_128379_("hasFilter", any);
  }

  static boolean hasAny(CompoundTag d) {
    return d.m_128471_("hasFilter");
  }

  static boolean hasFilter(CompoundTag d, int page) {
    String key = "allow" + page;
    return d.m_128425_(key, 9) && !d.m_128437_(key, 8).isEmpty();
  }

  static boolean allows(CompoundTag d, int page, ItemStack stack) {
    if (stack != null && !stack.m_41619_()) {
      String key = "allow" + page;
      if (!d.m_128425_(key, 9)) {
        return true;
      } else {
        ListTag tag = d.m_128437_(key, 8);
        if (tag.isEmpty()) {
          return true;
        } else {
          String id = keyOf(stack);
          if (id.isEmpty()) {
            return false;
          } else {
            for (int i = 0; i < tag.size(); i++) {
              if (id.equals(tag.m_128778_(i))) {
                return true;
              }
            }

            return false;
          }
        }
      }
    } else {
      return true;
    }
  }

  static boolean matchesExplicit(CompoundTag d, int page, ItemStack stack) {
    if (stack != null && !stack.m_41619_()) {
      String key = "allow" + page;
      if (!d.m_128425_(key, 9)) {
        return false;
      } else {
        ListTag tag = d.m_128437_(key, 8);
        if (tag.isEmpty()) {
          return false;
        } else {
          String id = keyOf(stack);
          if (id.isEmpty()) {
            return false;
          } else {
            for (int i = 0; i < tag.size(); i++) {
              if (id.equals(tag.m_128778_(i))) {
                return true;
              }
            }

            return false;
          }
        }
      }
    } else {
      return false;
    }
  }

  static List<String> scanPage(ServerPlayer p, CompoundTag d, int page) {
    LinkedHashSet<String> found = new LinkedHashSet<>();
    int end = Rows.end(Storage.rows(d, page));

    for (int i = 9; i < end; i++) {
      ItemStack s = Storage.read(p, d, page, i);
      if (s != null && !s.m_41619_()) {
        String id = keyOf(s);
        if (!id.isEmpty() && id.length() <= 128) {
          found.add(id);
        }
      }
    }

    return new ArrayList<>(found);
  }

  private static void handleQuery(ServerPlayer p, PageFilter.Query q) {
    if (p != null && p.m_6084_() && !p.m_5833_()) {
      CompoundTag d = PageInventory.state(p);
      int page = q.page();
      if (page >= 0 && page < Storage.size(d)) {
        String var4 = q.action();
        switch (var4) {
          case "bindings":
            PageBindings.manage(p, d, page);
            break;
          case "bindId":
          case "bind":
          case "unbind":
            boolean remove = var4.equals("unbind");
            boolean saved = PageBindings.update(p, d, page, q.ids(), remove, var4.equals("bindId"));
            Organize.sync(
                p,
                d,
                saved
                    ? (remove ? "已解除所选绑定" : "已绑定到第 " + (page + 1) + " 页")
                    : "未更新绑定，请核对物品或每页 256 种上限");
            break;
          case "load":
            Pages.NET.send(
                PacketDistributor.PLAYER.with(() -> p),
                new PageFilter.Reply(q.request(), page, false, getList(d, page)));
            break;
          case "scan":
            Pages.NET.send(
                PacketDistributor.PLAYER.with(() -> p),
                new PageFilter.Reply(q.request(), page, true, scanPage(p, d, page)));
            break;
          case "save":
            setList(d, page, q.ids());
            Organize.sync(p, d, "已保存第 " + (page + 1) + " 页物品白名单");
            Pages.NET.send(
                PacketDistributor.PLAYER.with(() -> p),
                new PageFilter.Reply(q.request(), page, false, getList(d, page)));
            break;
          case "add":
            List<String> merged = new ArrayList<>(getList(d, page));

            for (String id : q.ids()) {
              if (!merged.contains(id) && merged.size() < 256) {
                merged.add(id);
              }
            }

            setList(d, page, merged);
            Organize.sync(p, d, "已加入第 " + (page + 1) + " 页白名单");
        }
      }
    }
  }

  // Packet bound is expressed in UTF-16 code units. Keep a full supplementary character or none.
  static String previewName(String name) {
    if (name.length() <= 128) return name;
    return name.substring(0, Character.isHighSurrogate(name.charAt(127)) ? 127 : 128);
  }

  record Prompt(int page, String itemId, String itemName) {
    Prompt {
      itemName = previewName(itemName);
    }
  }

  record Query(int request, int page, String action, List<String> ids) {}

  record Reply(int request, int page, boolean scan, List<String> ids) {}
}
