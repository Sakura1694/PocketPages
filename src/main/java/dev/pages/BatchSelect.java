package dev.pages;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashSet;
import java.util.Set;

public final class BatchSelect {

    public record BatchMove(int token, int container, int sourcePage, int destPage, int[] logicalSlots) {
        public static void encode(BatchMove msg, FriendlyByteBuf buf) {
            buf.writeInt(msg.token);
            buf.writeInt(msg.container);
            buf.writeInt(msg.sourcePage);
            buf.writeInt(msg.destPage);
            buf.writeVarIntArray(msg.logicalSlots);
        }

        public static BatchMove decode(FriendlyByteBuf buf) {
            return new BatchMove(
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readInt(),
                buf.readVarIntArray(Rows.MAX * Rows.WIDTH)
            );
        }
    }

    private static final Set<Integer> selected = new LinkedHashSet<>();
    private static boolean modeActive = false;
    private static int sourcePage = -1;
    private static boolean dragging = false;
    private static boolean dragSelectState = true;
    private static int sequence = 0;

    public static boolean isModeActive() {
        return modeActive;
    }

    public static boolean hasSelection() {
        validatePage();
        return !selected.isEmpty();
    }

    public static int count() {
        validatePage();
        return selected.size();
    }

    public static boolean isSelected(int logicalSlot) {
        validatePage();
        return selected.contains(logicalSlot);
    }

    public static void toggleMode() {
        modeActive = !modeActive;
        if (!modeActive) {
            clear();
        } else {
            sourcePage = Pages.shown;
        }
    }

    public static void clear() {
        selected.clear();
        dragging = false;
        sourcePage = -1;
    }

    public static void resetAll() {
        modeActive = false;
        clear();
    }

    private static void validatePage() {
        if (sourcePage != -1 && sourcePage != Pages.shown) {
            selected.clear();
            sourcePage = Pages.shown;
        }
    }

    public static boolean onMousePressed(AbstractContainerScreen<?> screen, double mx, double my, int button) {
        if (!Client.visible(screen) || !screen.getMenu().getCarried().isEmpty()) return false;
        validatePage();

        if (button == 0 && !selected.isEmpty()) {
            Rails.Grid grid = Rails.grid(screen);
            if (grid != null && !Rails.book(screen)) {
                int tab = grid.tab(mx, my);
                if (tab >= 0 && tab != Pages.shown) {
                    sendTransfer(screen, tab);
                    return true;
                }
            }
        }

        boolean trigger = (button == 0) && (modeActive || Screen.hasControlDown());
        if (!trigger) return false;

        int logical = resolveLogicalSlot(screen, mx, my);
        if (logical < 9) return false;
        if (isSlotEmptyClient(screen, logical)) return true;

        sourcePage = Pages.shown;
        dragging = true;
        if (selected.contains(logical)) {
            selected.remove(logical);
            dragSelectState = false;
        } else {
            selected.add(logical);
            dragSelectState = true;
        }
        return true;
    }

    public static boolean onMouseDragged(AbstractContainerScreen<?> screen, double mx, double my, int button) {
        if (!dragging || button != 0 || !Client.visible(screen)) return false;
        int logical = resolveLogicalSlot(screen, mx, my);
        if (logical < 9) return true;

        if (dragSelectState) {
            if (!isSlotEmptyClient(screen, logical)) selected.add(logical);
        } else {
            selected.remove(logical);
        }
        return true;
    }

    public static void onMouseReleased() {
        dragging = false;
    }

    public static boolean onKeyPressed(int keyCode) {
        if (keyCode == 256 && (!selected.isEmpty() || modeActive)) {
            resetAll();
            return true;
        }
        return false;
    }

    public static void sendTransfer(AbstractContainerScreen<?> screen, int destPage) {
        validatePage();
        if (selected.isEmpty() || destPage == Pages.shown || Rails.busy()) return;

        int[] slots = selected.stream().mapToInt(Integer::intValue).toArray();
        int token = ++sequence;
        Pages.NET.sendToServer(new BatchMove(token, Client.menuId(screen), Pages.shown, destPage, slots));
        Rails.trackTransfer(token, Util.getMillis() + 5000L);
        clear();
    }

    public static void renderOverlay(AbstractContainerScreen<?> screen, GuiGraphics g) {
        validatePage();
        if (selected.isEmpty() && !modeActive) return;

        for (Slot slot : screen.getMenu().slots) {
            if (!Tools.main(slot)) continue;
            int logical = Rows.logical(slot.getSlotIndex(), Pages.firstRow);
            if (selected.contains(logical)) {
                int sx = screen.getGuiLeft() + slot.x;
                int sy = screen.getGuiTop() + slot.y;
                g.fill(sx, sy, sx + 16, sy + 16, 0x553B82F6);
                g.renderOutline(sx - 1, sy - 1, 18, 18, 0xFF60A5FA);
            }
        }

        Font font = Minecraft.getInstance().font;
        String tip = selected.isEmpty()
            ? "多选模式：左键点击或拖动选择物品 · ESC退出"
            : ("已选 " + selected.size() + " 格 · 点左侧页码栏转移 · ESC取消");
        int w = font.width(tip) + 12;
        int px = (screen.width - w) / 2;
        int py = Math.max(4, screen.getGuiTop() - 34);
        g.fill(px, py, px + w, py + 14, 0xCC1E3A8A);
        g.renderOutline(px, py, w, 14, 0xFF60A5FA);
        g.drawCenteredString(font, tip, screen.width / 2, py + 3, 0xFFFFFFFF);
    }

    private static int resolveLogicalSlot(AbstractContainerScreen<?> screen, double mx, double my) {
        if (Rails.open(screen)) {
            Rails.Grid grid = Rails.grid(screen);
            if (grid != null) {
                int cell = grid.cell(mx, my);
                if (cell >= 9) return cell;
            }
        }
        Slot slot = screen.getSlotUnderMouse();
        if (Tools.main(slot)) return Rows.logical(slot.getSlotIndex(), Pages.firstRow);
        return -1;
    }

    private static boolean isSlotEmptyClient(AbstractContainerScreen<?> screen, int logical) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return true;
        int phys = Rows.physical(logical, Pages.firstRow);
        if (phys >= 0) return mc.player.getInventory().getItem(phys).isEmpty();
        int row = (logical - 9) / 9;
        int col = (logical - 9) % 9;
        if (row >= 0 && row < Pages.preview.length && Pages.preview[row] != null) {
            Pages.Preview p = Pages.preview[row];
            if (p.page() == Pages.shown) return p.items()[col].isEmpty();
        }
        return true;
    }

    public static String handleServerBatchMove(ServerPlayer p, BatchMove msg) {
        if (p == null || !p.isAlive() || p.isSpectator()) return "玩家状态异常";
        AbstractContainerMenu menu = p.containerMenu;
        if (!Pages.canNavigate(p, msg.container()) || !menu.getCarried().isEmpty()) {
            return "界面已变化，请先放下手持物品";
        }

        CompoundTag data = Pages.state(p);
        int active = data.getInt("active");
        int totalPages = Storage.size(data);
        if (active != msg.sourcePage() || msg.destPage() < 0 || msg.destPage() >= totalPages || msg.destPage() == active) {
            return "页码无效或已切换，请重试";
        }
        if (data.getBoolean("frozen" + msg.destPage())) return "目标页已锁定";

        int maxLogical = Rows.end(Storage.rows(data, active));
        int moved = 0;
        int skippedLocked = 0;
        int skippedFull = 0;

        for (int logical : msg.logicalSlots()) {
            if (logical < 9 || logical >= maxLogical) continue;
            if (Organize.lockedAt(data, active, logical)) {
                skippedLocked++;
                continue;
            }
            ItemStack stack = Storage.read(p, data, active, logical);
            if (stack == null || stack.isEmpty()) continue;

            if (Storage.insert(p, data, msg.destPage(), stack, true)) {
                Storage.write(p, data, active, logical, ItemStack.EMPTY);
                moved++;
            } else {
                skippedFull++;
            }
        }

        if (moved == 0) {
            if (skippedFull > 0) return "目标页空间不足，未转移";
            if (skippedLocked > 0) return "选中格子均已锁定，未转移";
            return "未找到可转移的物品";
        }

        p.getInventory().setChanged();
        menu.broadcastChanges();

        String status = "已移至第 " + (msg.destPage() + 1) + " 页（共 " + moved + " 格"
            + (skippedFull > 0 ? ("，" + skippedFull + " 格空间不足保留") : "") + "）";
        Organize.sync(p, data, status);
        return "";
    }
}
