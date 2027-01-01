package dev.e1ixyz.servermanager;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;

/** Tells the hub's TitleScreen plugin once a second which servers are up and how many are on. The layout matches its ServerStatus. */
final class TitleScreenStatus {
  private static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from("titlescreen:status");
  private static final int ASLEEP = 0, STARTING = 1, ONLINE = 2, SOON = 3;

  private final ServerManagerPlugin plugin;
  private final ProxyServer proxy;

  TitleScreenStatus(ServerManagerPlugin plugin, ProxyServer proxy) {
    this.plugin = plugin;
    this.proxy = proxy;
  }

  void start() {
    proxy.getChannelRegistrar().register(CHANNEL);
    proxy.getEventManager().register(plugin, this);
    proxy.getScheduler().buildTask(plugin, this::send).repeat(Duration.ofSeconds(1)).schedule();
  }

  /** Only the proxy may use this channel, so a client can't fake a server's status. */
  @Subscribe
  public void onMessage(PluginMessageEvent event) {
    if (event.getIdentifier().equals(CHANNEL)) event.setResult(PluginMessageEvent.ForwardResult.handled());
  }

  private void send() {
    Config config = plugin.config();
    if (config == null || config.titleScreenServer == null || config.titleScreenServer.isBlank()) return;
    RegisteredServer hub = proxy.getServer(config.titleScreenServer).orElse(null);
    if (hub == null || hub.getPlayersConnected().isEmpty()) return;

    List<String> names = config.servers.keySet().stream().filter(name -> proxy.getServer(name).isPresent()).toList();
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (DataOutputStream out = new DataOutputStream(bytes)) {
      out.writeByte(names.size());
      for (String name : names) {
        out.writeUTF(name);
        out.writeByte(plugin.isComingSoon(name) ? SOON : plugin.isServerReady(name) ? ONLINE : plugin.isServerUp(name) ? STARTING : ASLEEP);
        out.writeInt(proxy.getServer(name).map(server -> Vanished.seenBy(proxy, null, server.getPlayersConnected()).size()).orElse(0));
      }
    } catch (IOException ex) {
      return;
    }
    hub.sendPluginMessage(CHANNEL, bytes.toByteArray());
  }
}
