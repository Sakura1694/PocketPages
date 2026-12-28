package dev.pages;

import static dev.pages.Pages.*;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.PacketDistributor;

final class PageNetwork {
  // Installed during client setup, before a connection can receive PLAY_TO_CLIENT packets.
  interface Views {
    void prompt(PageFilter.Prompt message);

    void offer(PageBindings.Offer message);

    void detail(Pages.Detail message);

    void window(Pages.CreativeWindow message);
  }

  static volatile Views views;

  static void encodePages(FriendlyByteBuf b, List<PageDraft.Entry> entries) {
    Directory d = entries instanceof Directory dir ? dir : new Directory(entries);
    b.m_130130_(d.size()).m_130130_(d.runs.size());
    d.runs.forEach(
        (start, v) -> {
          b.m_130130_(start);
          b.m_130072_(v.name(), 24);
          b.m_130130_(v.groups()).writeByte(v.rows());
        });
  }

  static Directory decodePages(FriendlyByteBuf b) {
    int count = b.m_130242_();
    int runs = b.m_130242_();
    if (count >= 0
        && runs >= 0
        && runs <= count
        && runs == 0 == (count == 0)
        && runs <= b.readableBytes() / 4) {
      Directory result = new Directory(count);
      int prev = -1;

      for (int i = 0; i < runs; i++) {
        int start = b.m_130242_();
        PageDraft.Entry entry =
            new PageDraft.Entry(b.m_130136_(24), b.m_130242_(), b.readUnsignedByte());
        if (start <= prev || start >= count || i == 0 && start != 0 || !entry.valid()) {
          throw new IllegalArgumentException("Invalid page range");
        }

        result.runs.put(start, entry);
        prev = start;
      }

      return result;
    } else {
      throw new IllegalArgumentException("Invalid directory");
    }
  }

  static boolean fitsSettings(List<PageDraft.Entry> entries, CategoryRules rules) {
    FriendlyByteBuf b = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
    try {
      encodePages(b, entries);
      rules.encode(b);
      return b.readableBytes() + 9 <= 32767;
    } finally {
      b.release();
    }
  }

  static void register() {
    NET.messageBuilder(Pages.Action.class, 0, NetworkDirection.PLAY_TO_SERVER)
        .encoder(
            (a, b) -> {
              b.m_130070_(a.op());
              b.writeInt(a.slot());
              b.writeInt(a.check());
              b.m_130070_(a.key());
              b.writeDouble(a.value());
              b.writeInt(a.equipment());
              b.writeInt(a.token());
              b.writeInt(a.menuId());
              b.writeInt(a.source());
            })
        .decoder(
            b -> {
              String op = b.m_130136_(16);
              int slot = b.readInt();
              int check = b.readInt();
              String key = op.equals("count") ? b.m_130136_(19) : b.m_130277_();
              return new Pages.Action(
                  op,
                  slot,
                  check,
                  key,
                  b.readDouble(),
                  b.readInt(),
                  b.readInt(),
                  b.readInt(),
                  b.readInt());
            })
        .consumerMainThread((a, c) -> handle(((Context) c.get()).getSender(), a))
        .add();
    NET.messageBuilder(Pages.Index.class, 1, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (a, b) -> {
              b.writeInt(a.page())
                  .writeInt(a.locks())
                  .writeInt(a.mode())
                  .writeInt(a.rule())
                  .writeByte(a.rows())
                  .writeByte(a.first())
                  .writeShort(a.clip());
              encodePages(b, a.names());
              b.m_130070_(a.status());
              b.writeInt(a.box());
              b.m_130091_(a.protectedSlots());
              b.writeBoolean(a.editing()).writeBoolean(a.autoPickup()).writeByte(a.boxMode());
            })
        .decoder(
            b ->
                new Pages.Index(
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readUnsignedByte(),
                    b.readUnsignedByte(),
                    b.readShort(),
                    decodePages(b),
                    b.m_130136_(128),
                    b.readInt(),
                    b.m_130093_(null, 9),
                    b.readBoolean(),
                    b.readBoolean(),
                    b.isReadable() ? b.readUnsignedByte() : -1))
        .consumerMainThread(
            (a, c) -> {
              if (!a.status().equals("page") || shown != a.page() || rows != a.rows()) {
                indexVersion++;
              }

              cheats = a.editing();
              autoPickup = a.autoPickup();
              boxId = a.box();
              boxLocks = BitSet.valueOf(a.protectedSlots());
              clipboard = a.clip();
              shown = a.page();
              locks = a.locks();
              mode = a.mode();
              boxMode = SortOrder.valid(a.boxMode()) ? a.boxMode() : mode;
              rule = a.rule();
              rows = a.rows();
              firstRow = a.first();
              labels = a.names();
              SIZE = a.names().size();
              if (!a.status().isEmpty()) {
                notice = a.status();
                revision++;
              }
            })
        .add();
    NET.messageBuilder(Pages.Results.class, 2, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              b.writeBoolean(r.reset());
              b.m_236828_(
                  r.items(),
                  (buf, h) -> {
                    buf.writeInt(h.page()).writeInt(h.slot());
                    buf.m_130072_(h.count(), 32);
                    buf.m_130070_(h.id());
                    buf.m_130070_(PageFilter.previewName(h.name()));
                    buf.m_130070_(h.translation());
                  });
            })
        .decoder(
            b -> {
              boolean reset = b.readBoolean();
              return new Pages.Results(
                  b.m_236845_(
                      buf ->
                          new Pages.Hit(
                              buf.readInt(),
                              buf.readInt(),
                              buf.m_130136_(32),
                              buf.m_130277_(),
                              buf.m_130277_(),
                              buf.m_130277_())),
                  reset);
            })
        .consumerMainThread(
            (r, c) -> {
              if (r.reset()) {
                hits = new ArrayList<>();
              }

              hits.addAll(r.items());
            })
        .add();
    NET.messageBuilder(EditSession.Reply.class, 3, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              b.writeInt(r.token()).writeBoolean(r.accepted()).writeInt(r.fingerprint());
              b.m_130072_(r.reason(), 128);
            })
        .decoder(
            b -> new EditSession.Reply(b.readInt(), b.readBoolean(), b.readInt(), b.m_130136_(128)))
        .consumerMainThread((r, c) -> lastReply = r)
        .add();
    NET.messageBuilder(CategoryRules.class, 21, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(CategoryRules::encode)
        .decoder(CategoryRules::decode)
        .consumerMainThread((rules, context) -> categories = rules)
        .add();
    NET.messageBuilder(Pages.Configure.class, 4, NetworkDirection.PLAY_TO_SERVER)
        .encoder(
            (a, b) -> {
              b.writeInt(a.request()).writeInt(a.selected());
              encodePages(b, a.entries());
              a.categories().encode(b);
            })
        .decoder(
            b ->
                new Pages.Configure(
                    b.readInt(), b.readInt(), decodePages(b), CategoryRules.decode(b)))
        .consumerMainThread(
            (a, c) -> {
              ServerPlayer p = ((Context) c.get()).getSender();
              if (p == null || !PacketLimiter.allow(p.m_20148_())) return;

              try (Undo undo = Undo.start(p, a.selected() >= 0)) {
                Organize.settings(p, a);
              }
            })
        .add();
    NET.messageBuilder(Pages.ConfigReply.class, 5, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (a, b) -> {
              b.writeInt(a.request()).writeInt(a.selected());
              encodePages(b, a.entries());
              b.m_130070_(a.error());
            })
        .decoder(
            b -> new Pages.ConfigReply(b.readInt(), b.readInt(), decodePages(b), b.m_130136_(128)))
        .consumerMainThread((r, c) -> configReply = r)
        .add();
    NET.messageBuilder(Pages.Preview.class, 6, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              b.m_130130_(r.page()).writeInt(r.serial()).writeByte(r.row()).writeShort(r.locked());

              for (int i = 0; i < 9; i++) {
                b.m_130055_(r.items()[i]);
                b.m_130072_(r.counts()[i], 32);
                b.writeInt(r.checks()[i]);
              }
            })
        .decoder(
            b -> {
              int page = b.m_130242_();
              int serial = b.readInt();
              int row = b.readUnsignedByte();
              int locked = b.readUnsignedShort();
              ItemStack[] items = new ItemStack[9];
              String[] counts = new String[9];
              int[] checks = new int[9];

              for (int i = 0; i < 9; i++) {
                items[i] = b.m_130267_();
                counts[i] = b.m_130136_(32);
                checks[i] = b.readInt();
              }

              return new Pages.Preview(page, serial, row, items, counts, locked, checks);
            })
        .consumerMainThread(
            (r, c) -> {
              if (r.row() < preview.length) {
                (r.serial() < 0 ? selectionRows : preview)[r.row()] = r;
              }
            })
        .add();
    NET.messageBuilder(Pages.Move.class, 7, NetworkDirection.PLAY_TO_SERVER)
        .encoder(
            (a, b) ->
                b.writeInt(a.token())
                    .writeInt(a.container())
                    .writeInt(a.source())
                    .writeInt(a.first())
                    .writeInt(a.slot())
                    .writeInt(a.check())
                    .writeInt(a.dest()))
        .decoder(
            b ->
                new Pages.Move(
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readInt()))
        .consumerMainThread(
            (a, c) -> {
              ServerPlayer p = ((Context) c.get()).getSender();
              if (p != null) {
                if (!Operations.acceptToken(p, a.token())) {
                  NET.send(PacketDistributor.PLAYER.with(() -> p), new Pages.Receipt(a.token(), Operations.REPLAY));
                  return;
                }
                String error;
                try (Undo undo = Undo.start(p, true)) {
                  error = Storage.transfer(p, a);
                }

                NET.send(
                    PacketDistributor.PLAYER.with(() -> p), new Pages.Receipt(a.token(), error));
              }
            })
        .add();
    NET.messageBuilder(Pages.Receipt.class, 8, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              b.writeInt(r.token());
              b.m_130070_(r.error());
            })
        .decoder(b -> new Pages.Receipt(b.readInt(), b.m_130136_(128)))
        .consumerMainThread((r, c) -> receipt = r)
        .add();
    Operations.register();
    ShelfOps.Request.register();
    PageFilter.register();
    PlayerEdits.register();
    HiddenInventory.register();
    NET.messageBuilder(Pages.Detail.class, 14, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              b.writeInt(r.menu()).writeInt(r.page()).writeInt(r.cell()).writeInt(r.token());
              b.m_130055_(r.item());
              b.m_130070_(r.count());
            })
        .decoder(
            b ->
                new Pages.Detail(
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.readInt(),
                    b.m_130267_(),
                    b.m_130136_(10)))
        .consumerMainThread((r, c) -> views.detail(r))
        .add();
    NET.messageBuilder(Pages.CreativeWindow.class, 13, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(
            (r, b) -> {
              for (ItemStack s : r.cells()) {
                b.m_130055_(s);
              }
            })
        .decoder(
            b -> {
              ItemStack[] cells = new ItemStack[27];

              for (int i = 0; i < 27; i++) {
                cells[i] = b.m_130267_();
              }

              return new Pages.CreativeWindow(cells);
            })
        .consumerMainThread((r, c) -> views.window(r))
        .add();
  }
}
