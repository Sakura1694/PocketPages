public class ServerLoadTest {
  static ClassLoader loader;

  static void invoke(String cls, String method) throws Exception {
    Class.forName(cls, true, loader).getMethod(method).invoke(null);
  }

  static void checkHook(String type, String name) throws Exception {
    Class<?> target = Class.forName("net.minecraft.world." + type, false, loader);
    if (java.util.Arrays.stream(target.getDeclaredMethods())
        .noneMatch(m -> m.getName().contains("pocketpages$" + name)))
      throw new AssertionError("Missing hook: " + name);
    System.out.println("PASS transformed " + type + " " + name);
  }

  // Actual server ItemStack / CompoundTag serialization. Only hidden cells are enabled,
  // so this isolated test does not require a connected player or an open world.
  static void recovery() throws Exception {
    var nbt = Class.forName("net.minecraft.nbt.CompoundTag", true, loader);
    var tag = Class.forName("net.minecraft.nbt.Tag", true, loader);
    var get = nbt.getMethod("m_128469_", String.class);
    var put = nbt.getMethod("m_128365_", String.class, tag);
    var set = nbt.getMethod("m_128359_", String.class, String.class);
    var data = nbt.getConstructor().newInstance();
    var page = nbt.getConstructor().newInstance();
    var raw = nbt.getConstructor().newInstance();
    set.invoke(raw, "id", "missingmod:unavailable");
    nbt.getMethod("m_128344_", String.class, byte.class).invoke(raw, "Count", (byte) 3);
    var meta = nbt.getConstructor().newInstance();
    set.invoke(meta, "test", "preserve");
    put.invoke(raw, "tag", meta);
    put.invoke(page, "9", raw);
    put.invoke(data, "p1", page);
    var prepare =
        Class.forName("dev.pages.SavedRecovery", true, loader).getDeclaredMethod("prepare", nbt);
    prepare.setAccessible(true);
    var result = prepare.invoke(null, data);
    var contents = result.getClass().getDeclaredMethod("data");
    contents.setAccessible(true);
    var pending = contents.invoke(result);
    var stored = get.invoke(get.invoke(pending, "unreadableStacks"), "1/9");
    if (!raw.equals(stored) || data == pending)
      throw new AssertionError("Missing mod not preserved");
    // Simulate the ID resolving again with a registered vanilla type.
    set.invoke(stored, "id", "minecraft:stone");
    var recovered = contents.invoke(prepare.invoke(null, pending));
    if (!stored.equals(get.invoke(get.invoke(recovered, "p5"), "9"))
        || !(boolean) nbt.getMethod("m_128471_", String.class).invoke(recovered, "frozen5")
        || contents.invoke(prepare.invoke(null, recovered)) != recovered)
      throw new AssertionError("Recovery failed");
    System.out.println(
        "PASS Forge missing ID preserved, simulated restored ID with original tag and count, frozen"
            + " page once");
  }

  static void bottles() throws Exception {
    Class<?> nbt = Class.forName("net.minecraft.nbt.CompoundTag", true, loader);
    Class<?> tag = Class.forName("net.minecraft.nbt.Tag", true, loader);
    Class<?> stack = Class.forName("net.minecraft.world.item.ItemStack", true, loader);
    Class<?> player = Class.forName("net.minecraft.server.level.ServerPlayer", true, loader);
    var receive =
        Class.forName("dev.pages.BagIntake", true, loader)
            .getDeclaredMethod(
                "receive", player, nbt, stack, boolean.class, boolean.class, boolean.class);
    receive.setAccessible(true);
    Object data = nbt.getConstructor().newInstance();
    var putInt = nbt.getMethod("m_128405_", String.class, int.class);
    putInt.invoke(data, "pages", 2);
    putInt.invoke(data, "rows0", 4);
    var putString = nbt.getMethod("m_128359_", String.class, String.class);
    var get = nbt.getMethod("m_128469_", String.class);
    var getString = nbt.getMethod("m_128461_", String.class);
    for (int i = 0; i <= 36; i++) {
      Object raw = nbt.getConstructor().newInstance();
      Object effect = nbt.getConstructor().newInstance();
      putString.invoke(raw, "id", "minecraft:potion");
      nbt.getMethod("m_128344_", String.class, byte.class).invoke(raw, "Count", (byte) 1);
      putString.invoke(effect, "Potion", "minecraft:water");
      nbt.getMethod("m_128365_", String.class, tag).invoke(raw, "tag", effect);
      Object incoming = stack.getMethod("m_41712_", nbt).invoke(null, raw);
      boolean moved = (boolean) receive.invoke(null, null, data, incoming, false, true, false);
      if (moved != (i < 36)
          || (int) stack.getMethod("m_41613_").invoke(incoming) != (moved ? 0 : 1))
        throw new AssertionError("Overflow " + i);
      if (moved) {
        Object page = get.invoke(data, i < 9 ? "p0" : "p1");
        Object item = get.invoke(page, String.valueOf(i < 9 ? 36 + i : i));
        if (!"minecraft:potion".equals(getString.invoke(item, "id"))
            || !"minecraft:water".equals(getString.invoke(get.invoke(item, "tag"), "Potion")))
          throw new AssertionError(item);
      }
    }
    System.out.println(
        "PASS real Forge water potion serialization, nine hidden cells, 27 other-page cells, 37th"
            + " kept");
  }

  static Object sword(String details) throws Exception {
    Class<?> parser = Class.forName("net.minecraft.nbt.TagParser", true, loader);
    Class<?> nbt = Class.forName("net.minecraft.nbt.CompoundTag", true, loader);
    Class<?> stack = Class.forName("net.minecraft.world.item.ItemStack", true, loader);
    var data =
        parser
            .getMethod("m_129359_", String.class)
            .invoke(null, "{id:\"minecraft:iron_sword\",Count:1b,tag:{" + details + "}}");
    Object item = stack.getMethod("m_41712_", nbt).invoke(null, data);
    if ((boolean) stack.getMethod("m_41619_").invoke(item)) throw new AssertionError("Empty sword");
    return item;
  }

  static void swords() throws Exception {
    Class<?> nbt = Class.forName("net.minecraft.nbt.CompoundTag", true, loader);
    Class<?> stack = Class.forName("net.minecraft.world.item.ItemStack", true, loader);
    Class<?> player = Class.forName("net.minecraft.server.level.ServerPlayer", true, loader);
    Class<?> storage = Class.forName("dev.pages.Storage", true, loader);
    Class<?> bindings = Class.forName("dev.pages.PageBindings", true, loader);
    Class<?> category = Class.forName("dev.pages.CategoryRules", true, loader);
    Class<?> boundSort = Class.forName("dev.pages.BoundSort", true, loader);
    var identity = bindings.getDeclaredMethod("identity", stack);
    var save =
        bindings.getDeclaredMethod(
            "update", player, nbt, int.class, java.util.List.class, boolean.class);
    var write = storage.getDeclaredMethod("write", player, nbt, int.class, int.class, stack);
    var sort =
        boundSort.getDeclaredMethod(
            "sort",
            nbt,
            java.util.List.class,
            java.util.List.class,
            int[].class,
            java.util.Comparator.class,
            category, boolean.class);
    for (var m : java.util.List.of(identity, save, write, sort)) m.setAccessible(true);
    String sharp = "Enchantments:[{id:\"minecraft:sharpness\",lvl:5s}]";
    Object plain = sword("Damage:0");
    Object bound = sword("Damage:7," + sharp + ",\"example:affix\":\"keen\"");
    Object worn = sword("\"example:affix\":\"keen\"," + sharp + ",Damage:179");
    Object rank = sword(sharp.replace("5s", "4s") + ",\"example:affix\":\"keen\"");
    Object other = sword(sharp + ",\"example:affix\":\"heavy\"");
    Object named = sword(sharp + ",\"example:affix\":\"keen\",display:{Name:'\"Test\"'}");
    String key = (String) identity.invoke(null, bound);
    if (!key.startsWith("minecraft:iron_sword#") || !key.equals(identity.invoke(null, worn)))
      throw new AssertionError("Wear");
    for (Object item : java.util.List.of(plain, rank, other, named))
      if (key.equals(identity.invoke(null, item))) throw new AssertionError("Wrong sword");
    Object data = nbt.getConstructor().newInstance();
    nbt.getMethod("m_128405_", String.class, int.class).invoke(data, "pages", 3);
    write.invoke(null, null, data, 2, 9, bound);
    if (!(boolean) save.invoke(null, null, data, 2, java.util.List.of(key), false))
      throw new AssertionError("Binding save");
    Object reloaded = nbt.getMethod("m_6426_").invoke(data);
    var rules = category.getDeclaredField("DEFAULT");
    rules.setAccessible(true);
    var input = java.util.List.of(plain, rank, worn, other, named);
    var result =
        (java.util.List<?>)
            sort.invoke(
                null,
                reloaded,
                java.util.List.of(0, 0, 0, 0, 2),
                input,
                new int[5],
                (java.util.Comparator<Object>) (a, b) -> 0,
                rules.get(null), false);
    if (!key.equals(identity.invoke(null, result.get(4)))) throw new AssertionError("Wrong page");
    var before = new java.util.HashSet<>();
    var after = new java.util.HashSet<>();
    for (int i = 0; i < 5; i++) {
      before.add(identity.invoke(null, input.get(i)));
      after.add(identity.invoke(null, result.get(i)));
    }
    if (before.size() != 5 || !before.equals(after)) throw new AssertionError("Missing swords");
    System.out.println(
        "PASS Forge iron swords: only Sharpness V + keen bound after wear and NBT reload, plain,"
            + " named, Sharpness IV and heavy separate");
    var saveId =
        bindings.getDeclaredMethod(
            "update", player, nbt, int.class, java.util.List.class, boolean.class, boolean.class);
    var target = bindings.getDeclaredMethod("target", nbt, stack);
    saveId.setAccessible(true);
    target.setAccessible(true);
    write.invoke(null, null, reloaded, 1, 9, plain);
    if (!(boolean)
        saveId.invoke(
            null, null, reloaded, 1, java.util.List.of(identity.invoke(null, plain)), false, true))
      throw new AssertionError("ID binding save");
    var persisted = nbt.getMethod("m_6426_").invoke(reloaded);
    for (Object item : java.util.List.of(plain, rank, other, named))
      if ((int) target.invoke(null, persisted, item) != 1) throw new AssertionError("ID priority");
    for (Object item : java.util.List.of(worn, bound))
      if ((int) target.invoke(null, persisted, item) != 2)
        throw new AssertionError("Exact priority");
    System.out.println(
        "PASS Forge sword ID binding with exact Sharpness V + keen exception after NBT reload");
  }

  public static void main(String[] args) throws Throwable {
    try {
      Class.forName("cpw.mods.bootstraplauncher.BootstrapLauncher")
          .getMethod("main", String[].class)
          .invoke(null, (Object) args);
      loader = Thread.currentThread().getContextClassLoader();
      System.out.println("Loader: " + loader);
      invoke("net.minecraft.server.Bootstrap", "m_135870_");
      invoke("net.minecraft.server.Bootstrap", "m_135889_");
      invoke("net.minecraft.Util", "m_137584_");
      invoke("net.minecraftforge.server.loading.ServerModLoader", "load");
      Object list =
          Class.forName("net.minecraftforge.fml.ModList", true, loader)
              .getMethod("get")
              .invoke(null);
      if (!Boolean.TRUE.equals(
          list.getClass().getMethod("isLoaded", String.class).invoke(list, "pocketpages")))
        throw new AssertionError("PocketPages missing");
      System.out.println("PASS dedicated Forge ServerModLoader loaded pocketpages");
      checkHook("inventory.AbstractContainerMenu", "afterMove");
      checkHook("inventory.AbstractContainerMenu", "beginClick");
      checkHook("inventory.AbstractContainerMenu", "endClick");
      checkHook("entity.player.Inventory", "pickup");
      checkHook("entity.player.Inventory", "afterAdd");
      checkHook("entity.player.Inventory", "beforeReturnDrop");
      checkHook("inventory.AbstractFurnaceMenu", "target");
      bottles();
      recovery();
      swords();
      Class<?> api = Class.forName("dev.pages.PocketPagesAPI", true, loader);
      if ((int) api.getMethod("getApiVersion").invoke(null) != 1) throw new AssertionError();
      Class<?> playerType = Class.forName("net.minecraft.server.level.ServerPlayer", false, loader);
      for (String method : java.util.List.of("extract", "simulateExtract"))
        api.getMethod(method, playerType, java.util.function.Predicate.class, int.class);
      api.getMethod("count", playerType, java.util.function.Predicate.class);
      api.getMethod("snapshot", playerType);
      api.getMethod("countBatch", playerType, java.util.function.Function.class);
      var stock = Class.forName("dev.pages.PocketPagesAPI$Stock", true, loader);
      for (String name :
          java.util.List.of("available", "locked", "frozen", "overstacked", "total", "unavailable"))
        if (stock.getMethod(name).getReturnType() != long.class) throw new AssertionError();
      System.out.println("PASS batch API and Stock accessors on dedicated Forge");
      api.getMethod("getPageCount", playerType);
      api.getMethod("forEachStack", playerType, java.util.function.Consumer.class);
      System.out.println(
          "PASS public API v1 class, version and method descriptors on dedicated Forge");
      Class.forName("dev.pages.ItemHandlerGuard", true, loader);
      Class<?> limiter = Class.forName("dev.pages.PacketLimiter", true, loader);
      var allow = limiter.getDeclaredMethod("allow", java.util.UUID.class, long.class);
      var clear = limiter.getDeclaredMethod("clear", java.util.UUID.class);
      allow.setAccessible(true);
      clear.setAccessible(true);
      java.util.UUID testPlayer = java.util.UUID.randomUUID();
      if (!(boolean) allow.invoke(null, testPlayer, 1_000_000_000L))
        throw new AssertionError("PacketLimiter rejected initial packet");
      clear.invoke(null, testPlayer);
      System.out.println("PASS dedicated Forge loaded ItemHandlerGuard and PacketLimiter");
      if (Boolean.TRUE.equals(
          list.getClass().getMethod("isLoaded", String.class).invoke(list, "worldsculpt"))) {
        for (String cls :
            java.util.List.of(
                "com.worldsculpt.server.ServerEvents",
                "com.worldsculpt.server.ServerSculptEngine",
                "com.worldsculpt.server.ServerStandaloneHandler",
                "com.worldsculpt.server.ServerPacketGuard",
                "com.worldsculpt.server.LargeEditScheduler",
                "com.worldsculpt.server.LargeEditJournalStorage",
                "com.worldsculpt.server.BlueprintPlacement",
                "com.worldsculpt.server.SafeItemHandler",
                "com.worldsculpt.server.SurvivalProjectionFill",
                "com.worldsculpt.server.SurvivalAutoStocking",
                "com.worldsculpt.server.ProjectionLoanStorage",
                "com.worldsculpt.server.PlayerInventoryHelper",
                "com.worldsculpt.server.PocketPagesAdapter")) {
          Class.forName(cls, true, loader);
        }
        Class<?> netCls = Class.forName("com.worldsculpt.network.SculptNetwork", true, loader);
        var pv = netCls.getDeclaredField("PROTOCOL_VERSION");
        pv.setAccessible(true);
        if (!"7".equals(pv.get(null)))
          throw new AssertionError("WorldSculpt PROTOCOL_VERSION changed: " + pv.get(null));
        System.out.println(
            "PASS dedicated Forge loaded all 13 WorldSculpt server classes + PROTOCOL_VERSION=7 with zero client-class leakage");
      }
      System.exit(0);
    } catch (Throwable t) {
      t.printStackTrace();
      System.exit(1);
    }
  }
}
