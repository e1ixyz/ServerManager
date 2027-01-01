package dev.e1ixyz.servermanager;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;

import java.util.Collection;
import java.util.List;

/** Who's vanished. ServerBridge, another plugin, knows that. Without it nobody is. */
public final class Vanished {
  private Vanished() {}

  /** The ones this viewer may know are online. The console sees everyone, and null is for what everybody sees. */
  public static List<Player> seenBy(ProxyServer proxy, CommandSource viewer, Collection<Player> players) {
    return players.stream().filter(p -> seenBy(proxy, viewer, p)).toList();
  }

  public static boolean seenBy(ProxyServer proxy, CommandSource viewer, Player target) {
    if (viewer instanceof Player player) return ask(proxy, "canSee", true, player, target);
    return viewer != null || !is(proxy, target);
  }

  public static boolean is(ProxyServer proxy, Player target) { return ask(proxy, "isVanished", false, target); }

  private static boolean ask(ProxyServer proxy, String question, boolean otherwise, Player... about) {
    Object bridge = proxy.getPluginManager().getPlugin("serverbridgeproxy").flatMap(c -> c.getInstance()).orElse(null);
    if (bridge == null) return otherwise;
    Class<?>[] types = new Class<?>[about.length];
    java.util.Arrays.fill(types, Player.class);
    try {
      return (boolean) bridge.getClass().getMethod(question, types).invoke(bridge, (Object[]) about);
    } catch (ReflectiveOperationException ex) {
      return otherwise; // an older version
    }
  }
}
