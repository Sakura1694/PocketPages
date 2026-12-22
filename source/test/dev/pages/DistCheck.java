package dev.pages;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

/** Check the full mod dependency graph even on a build classpath that contains client classes. */
final class DistCheck {
  static void run(JarFile jar) throws IOException {
    var todo = new ArrayDeque<String>();
    var seen = new HashSet<String>();
    var reference = Pattern.compile("dev/pages/[A-Za-z0-9_$]+");
    todo.add("dev/pages/Pages");
    while (!todo.isEmpty()) {
      String name = todo.removeFirst();
      if (!seen.add(name)) continue;
      String bytes;
      try (var stream = jar.getInputStream(jar.getJarEntry(name + ".class"))) {
        bytes = new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1);
      }
      for (String prefix :
          List.of("net/minecraft/client/", "net/minecraftforge/client/", "com/mojang/blaze3d/")) {
        if (bytes.contains(prefix)) throw new AssertionError(name + " depends on " + prefix);
      }
      var refs = reference.matcher(bytes);
      while (refs.find()) {
        String target = refs.group();
        if (jar.getJarEntry(target + ".class") != null) todo.addLast(target);
      }
    }
    Regression.check(
        seen.contains("dev/pages/PageFilter") && seen.contains("dev/pages/PageNetwork"));
    System.out.println(
        "PASS no Minecraft/Forge client or rendering dependencies from mod entry point: "
            + seen.size()
            + " classes");
    // Read the annotation without booting the Forge event bus in this isolated JVM.
    ClassNode node = new ClassNode();
    try (var stream = jar.getInputStream(jar.getJarEntry("dev/pages/ClientViews.class"))) {
      new ClassReader(stream).accept(node, ClassReader.SKIP_CODE);
    }
    var sub =
        node.visibleAnnotations.stream()
            .filter(a -> a.desc.equals("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;"))
            .findFirst()
            .orElseThrow();
    var values = sub.values;
    var sides = (List<?>) values.get(values.indexOf("value") + 1);
    Regression.check(sides.size() == 1 && ((String[]) sides.get(0))[1].equals("CLIENT"));
    Regression.check(((String[]) values.get(values.indexOf("bus") + 1))[1].equals("MOD"));
    Regression.check(PageNetwork.views == null);
    ClientViews.installViews();
    Regression.check(PageNetwork.views instanceof ClientViews);
    System.out.println(
        "PASS client-only setup installs handlers for whitelist, item detail and creative window");
  }
}
