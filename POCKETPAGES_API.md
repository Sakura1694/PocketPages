# PocketPages API v1 · WorldSculpt 接入说明

适用 Minecraft 1.20.1、Forge 47.x、Java 17。PocketPages 3.1.0 首次提供本接口。模组 ID 为 `pocketpages`。源码见 [PocketPagesAPI.java](source/clean/dev/pages/PocketPagesAPI.java)。

## 可直接交给 Gemini 的任务

只修改 WorldSculpt。为 PocketPages 编写一个可选的服务端适配器，所有贷款统计、检测和扣除共用它。请按下文的真实接口实现并测试，删除对同一批物品的重复扫描。不要反射遍历玩家内部字段、操作分页 NBT、调用内部 Storage 或切换玩家的当前页。保留现有服务端贷款身份校验和账本规则，不得按物品 ID 直接认定贷款归属。没有足够信息确定物品来源时暂停该笔结算。

1. 先用 Forge ModList.get().isLoaded("pocketpages") 判断。未安装时使用原版路径。安装但没有 API、版本不支持或调用失败时标为“不完整”，保留欠款并停止依赖完整库存的结算。不能当作库存为零或自动切换到原版重扣。
2. 已安装时再延迟加载适配器。可用 JAR 作 compileOnly 依赖，禁止打包进 WorldSculpt。也可用 Class.forName("dev.pages.PocketPagesAPI") 和 getMethod 只解析下表公开方法并缓存。先验证 getApiVersion() == 1 和所需方法签名。处理 3.0.5 类缺失、LinkageError 和反射调用异常。避免在公共入口的字段或方法签名直接引用可选类。
3. 只在服务端主线程、真实在线存活非旁观玩家上调用。不要在玩家背包操作中间、异步任务或客户端执行。不要每 tick 全量扫描。每次结算重新读取，不能拿旧快照作扣款依据。
4. 用 API 作为快捷栏和分页的唯一来源。原版副手、装备、光标及其他独立容器按自身业务规则单独处理。切勿再叠加 Inventory.items 或玩家 ITEM_HANDLER 的重叠格子，即使未来新增通用接口也一样。
5. 服务端为每笔结算生成唯一事务 ID，保存待处理状态并防重。检查实际返回值后才结算。崩溃、调用异常或结果不明时先对账，禁止盲目重试。提交接入代码、测试和兼容版本说明。

## Java 接口

入口为 `dev.pages.PocketPagesAPI`，均为 public static。p 表示 ServerPlayer，match 为 Predicate<ItemStack>，n 为正 int。

| 调用 | 返回值 | 说明 |
|---|---|---|
| getApiVersion() | int | 当前为 1，独立于模组版本 |
| getPageCount(p) | int | 总页数，含空页 |
| snapshot(p) | List<PocketPagesAPI.Slot> | 非空格的不可变列表，物品为独立副本 |
| forEachStack(p, Consumer<ItemStack>) | void | 遍历非空格的物品副本 |
| count(p, match) | long | 符合条件的物品件数，含被保护的物品 |
| simulateExtract(p, match, n) | int | 最多可扣多少，范围 0 到 n，不预留、不扣款 |
| extract(p, match, n) | int | 只在足额时扣除并返回 n，数量不足返回 0，异常另行处理 |

Slot 的访问器为 page()、slot()、locked()、stack()。page 为 -1 表示共享快捷栏，slot 为 0 到 8。普通页从 0 起，slot 从 9 起，为逻辑槽位。扫描顺序是快捷栏、当前页全部行、其余有数据的页面。每页按逻辑槽位递增。位置只在当前快照中有效。相同物品在不同位置要分别计算。回调只读、不可重入，不要在回调里访问或修改真实背包、切换页面或调用其他背包 API。一次遍历遇到异常应丢弃已有的部分统计。

锁定格、冻结页和超出合法堆叠的物品不能扣除。快捷栏独立，不受页面冻结影响。查询沿用正常的分页状态初始化及待结算消耗处理。扣除前检查位置、数量、NBT 和保护状态，写入后复核。写入异常时反向尝试回滚，回滚异常附加到原异常。对实际写入清除旧撤回并请求客户端同步，已提交的扣除不会因同步异常而重扣。此接口只处理单次在线背包操作，不提供跨模组账本原子提交、跨重启去重或多个不同材料的一揽子事务。

## 接入示例

以下类放到仅在 API v1 可用时加载的模块内。match 由 WorldSculpt 根据真实物品、贷款标记、所有者 UUID 和服务端账本生成。不要将客户端传入的条件直接用于扣款。

```java
import dev.pages.PocketPagesAPI;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

final class WorldSculptPages {
    static int pay(ServerPlayer player, Predicate<ItemStack> match, int amount) {
        if (PocketPagesAPI.getApiVersion() != 1) throw new IllegalStateException();
        if (PocketPagesAPI.simulateExtract(player, match, amount) < amount) return 0;
        return PocketPagesAPI.extract(player, match, amount);
    }
}
```

只做检测时优先使用 count。需要识别嵌套背包时可遍历 snapshot 的副本并按来源路径去重，限制递归深度和工作量。API 不递归统计潜影盒或随身容器的内部物品。修改副本不会影响原库存。不要把盒内物品当成可由 extract 直接扣除的库存，不要因内部物品匹配就扣除整个盒子。无法可靠写回的容器只做检测，保留欠款。

## 升级验收

每次更新任一模组都测试未装、3.0.5 无接口、3.1.0 API v1、未知接口版本。测试滚动到第 20 行、切页、同名不同贷款标记、锁格、冻结、数量不足、相同请求重放、扣除后撤回、死亡重登、嵌套容器、专用服务器运行及两端显示。检验扣除前后总量差与账本一致。未来优先按 API 主版本和签名判断兼容，避免依赖内部存档字段。
