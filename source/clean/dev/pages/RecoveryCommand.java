package dev.pages;

import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;

/** Read-only /pocketpages inspect [player] diagnostic command. Never mutates player data. */
final class RecoveryCommand {
  private RecoveryCommand() {}

  static void register(RegisterCommandsEvent event) {
    event
        .getDispatcher()
        .register(
            Commands.m_82127_("pocketpages")
                .then(
                    Commands.m_82127_("inspect")
                        .executes(ctx -> report(ctx.getSource(), ctx.getSource().m_81375_()))
                        .then(
                            Commands.m_82129_("player", EntityArgument.m_91466_())
                                .requires(src -> src.m_6761_(2))
                                .executes(
                                    ctx ->
                                        report(
                                            ctx.getSource(),
                                            EntityArgument.m_91474_(ctx, "player"))))));
  }

  private static int report(CommandSourceStack source, ServerPlayer target) {
    List<PocketPagesAPI.RecoveryIssue> issues;
    try {
      issues = PocketPagesAPI.inspectRecoveryIssues(target);
    } catch (RuntimeException ex) {
      source.m_81352_(Component.m_237113_("分页背包检测失败: " + ex.getMessage()));
      return 0;
    }
    String name = target.m_7755_().getString();
    if (issues.isEmpty()) {
      source.m_288197_(
          () -> Component.m_237113_("§a[分页背包] 玩家 " + name + " 未发现异常或待恢复物品，跨页库存状态健康。"), false);
      return 1;
    }
    long blockingCount = issues.stream().filter(PocketPagesAPI.RecoveryIssue::blocking).count();
    long isolatedCount = issues.size() - blockingCount;
    source.m_288197_(
        () ->
            Component.m_237113_(
                "§e[分页背包] 玩家 "
                    + name
                    + " 共检测到 "
                    + issues.size()
                    + " 条异常/待恢复记录（已安全隔离 "
                    + isolatedCount
                    + " 条，待重登恢复 "
                    + blockingCount
                    + " 条；原始数据均已完整保留）："),
        false);
    int limit = Math.min(20, issues.size());
    for (int i = 0; i < limit; i++) {
      PocketPagesAPI.RecoveryIssue item = issues.get(i);
      String loc = formatLocation(item.page(), item.slot());
      String srcLabel =
          switch (item.source()) {
            case "unreadableStacks" -> "隔离库";
            case "hidden_slot" -> "隐藏页";
            case "legacy_extra" -> "旧储备";
            default -> item.source();
          };
      String line =
          (i + 1)
              + ". ["
              + srcLabel
              + "] "
              + loc
              + " | ID: "
              + item.itemId()
              + " x"
              + item.count()
              + " | 原因: "
              + item.reason()
              + " | 建议: "
              + item.hint();
      source.m_288197_(() -> Component.m_237113_("§7" + line), false);
    }
    if (issues.size() > limit) {
      int more = issues.size() - limit;
      source.m_288197_(() -> Component.m_237113_("§8... 还有 " + more + " 条未展开"), false);
    }
    return issues.size();
  }

  static String formatLocation(int page, int slot) {
    if (page == -1 && slot >= 0 && slot < 9) {
      return "快捷栏第 " + (slot + 1) + " 格";
    }
    if (page >= 0 && slot >= 9) {
      int row = ((slot - 9) / 9) + 1;
      int col = ((slot - 9) % 9) + 1;
      return "第 " + (page + 1) + " 页 第 " + row + " 行 第 " + col + " 格";
    }
    if (page >= 0) {
      return "第 " + (page + 1) + " 页" + (slot >= 0 ? (" 槽位 " + slot) : "");
    }
    return "未知位置";
  }
}
