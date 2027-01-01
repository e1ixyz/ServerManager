package dev.e1ixyz.servermanager;

import org.slf4j.Logger;
import org.yaml.snakeyaml.Yaml;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Config {
  public String kickMessage = "Server Starting";
  public int startupGraceSeconds = 15;
  public int stopGraceSeconds = 60;
  public int reconnectWindowSeconds = 60;

  public Motd motd = new Motd();
  public ServerMenu serverMenu = new ServerMenu();
  /** Servers players can pick as their join server, besides "last". Empty means every managed server. */
  public List<String> joinChoices = new ArrayList<>();
  /** The server running the TitleScreen plugin, which gets everyone's status each second. Empty turns that off. */
  public String titleScreenServer = "";
  public Map<String, ServerConfig> servers = new LinkedHashMap<>();
  /** Optional forced-host overrides keyed by hostname (case-insensitive). */
  public Map<String, ForcedHost> forcedHosts = new LinkedHashMap<>();
  public Messages messages = new Messages();
  public Whitelist whitelist = new Whitelist();
  public Maps maps = new Maps();
  public Moderation moderation = new Moderation();
  public AutoIpBan autoIpBan = new AutoIpBan();
  public Compatibility compatibility = new Compatibility();
  public Discord discord = new Discord();

  public static final class Motd {
    public String offline  = "<gray>Your Network</gray> <gray>- <white><server></white></gray>";
    public String offline2 = "<red><bold>Server Offline - Join to Start</bold></red>";
    public String starting = "<yellow><bold>Server Starting</bold></yellow> <white><server></white>";
    public String starting2 = "<gray>Please wait...</gray>";
    public String online   = "<gray>Your Network</gray> <gray>- <white><server></white></gray>";
    public String online2  = "<green><bold>Server Online</bold></green>";
  }

  /**
   * Reskin for the {@code /server} chat menu (replaces Velocity's built-in). All strings are
   * MiniMessage. Placeholders: entry -&gt; &lt;server&gt; &lt;count&gt; &lt;state&gt;;
   * tooltipHeader -&gt; &lt;server&gt; &lt;count&gt;; tooltipPlayer -&gt; &lt;player&gt;; tooltipMore -&gt; &lt;count&gt;.
   * Toggling {@code enabled} takes effect on proxy restart; every other field is live on /sm reload.
   */
  public static final class ServerMenu {
    public boolean enabled = true;
    public String header  = "Servers:";
    public String footer  = "Click a server to join it.";
    public String entry   = "- <server>, <state>, <count> online, <version>";
    /** Rendered in the entry's <version> slot from the backend's last ping; blank when offline/unknown. */
    public String version = "<version>";
    public String stateOnline  = "on";
    public String stateOffline = "asleep";
    public String tooltipHeader = "<server>: <count> online";
    public String tooltipPlayer = "- <player>";
    public String tooltipEmpty  = "Nobody's on.";
    public String tooltipMore   = "and <count> more";
    public int tooltipMaxPlayers = 15;
    public boolean showOffline = true;
    /** Open as a ChatMenu screen instead of chat. Needs ChatMenu 2.5+ on every backend. */
    public boolean dialog = false;
    public String title = "Servers";
    /** Optional line about each server, shown in the screen. */
    public Map<String, String> descriptions = new LinkedHashMap<>();
  }

  public static final class Messages {
    public String startingQueued = "Starting <server>... You'll be sent automatically.";
    public String startFailed    = "<dark_red>Failed to start <white><server></white>. Try again.</dark_red>";
    public String readySending   = "<server> is ready. Sending you now...";
    public String timeout        = "<dark_red><white><server></white> didn't come up in time.</dark_red>";
    public String unknownServer  = "<dark_red>Unknown server <white><server></white>.</dark_red>";
    public String noPermission   = "<dark_red>You don't have permission to do that.</dark_red>";
    public String usage          = "Usage: /sm start|stop|status|hold|updateplugins|preference ...";
    public String helpHeader     = "ServerManager commands:";
    public String holdUsage      = "Usage: /sm hold <server> <duration|forever|clear>";
    public String updatePluginsUsage = "Usage: /sm updateplugins <server> <waiting>";
    public String updatePluginsBusy = "<dark_red>Another plugin update workflow is already running.</dark_red>";
    public String updatePluginsPreparing = "Starting <waiting> before restarting <server>...";
    public String updatePluginsMoving = "<waiting> is ready. Moving all players before restarting <server>...";
    public String updatePluginsRestarting = "Restarting <server> now...";
    public String updatePluginsReturning = "<server> is back online. Sending players there now...";
    public String updatePluginsComplete = "Plugin update flow complete. Players were returned to <server>.";
    public String updatePluginsFailed = "<dark_red>Plugin update flow failed: <white><reason></white></dark_red>";
    public String updatePluginsSameServer = "<dark_red><white><server></white> and <white><waiting></white> must be different servers.</dark_red>";
    public String updatePluginsPlayerWaiting = "Plugin updates are in progress. Sending you to <waiting>...";
    public String updatePluginsPlayerReturning = "Plugin updates finished. Sending you to <server>...";
    public String holdSet        = "<server> will stay online for the next <duration>.";
    public String holdStatus     = "<server> hold remaining: <duration>.";
    public String holdCleared    = "Hold cleared for <server>.";
    public String holdNotActive  = "<dark_red><white><server></white> is not currently held.</dark_red>";
    public String holdInvalidDuration = "<dark_red>Unknown duration '<white><duration></white>'.</dark_red>";
    public String holdStatusSuffix = "(hold: <duration>)";
    public String holdRestartWarning1m = "<server> will restart in 1 minute.";
    public String holdRestartWarning5s = "<server> will restart in 5 seconds.";
    public String holdRestartNow = "<server> is restarting now...";
    public String reloadSuccess  = "ServerManager reloaded successfully.";
    public String reloadFailed   = "<dark_red>Reload failed. Check console for details.</dark_red>";
    public String notWhitelistedBackend = "<dark_red>You are not whitelisted on <white><server></white>.</dark_red>";
    public String comingSoon = "<server> is coming soon.";
    public String started        = "Started <server>.";
    public String alreadyRunning = "<dark_red><white><server></white> is already running.</dark_red>";
    public String stopped        = "Stopped <server>.";
    public String stopKick       = "<server> is stopping. Please rejoin later.";
    public String alreadyStopped = "<dark_red><white><server></white> is not running.</dark_red>";
    public String craftyManaged  = "<dark_red>Lifecycle is managed by Crafty Controller, use the Crafty panel to start/stop/restart <white><server></white>.</dark_red>";
    public String craftyOfflineKick   = "<dark_red><white><server></white> is offline right now.<newline>Ask an admin to bring it online, then rejoin.</dark_red>";
    public String craftyOfflineQueued = "<server> is offline. You'll be sent automatically if it comes online.";
    public String statusHeader   = "Managed servers:";
    public String statusLine     = "<server>: <state>";
    public String stateOnline    = "<green>online</green>";
    public String stateOffline   = "<red>offline</red>";
    public String bannedMessage  = "You are banned.<newline>Reason: <reason><newline>Expires: <expiry>";
    public String mutedMessage   = "You are muted.<newline>Reason: <reason><newline>Expires: <expiry>";
    public String kickedMessage  = "You were kicked.<newline>Reason: <reason>";
    public String warnMessage    = "You have been warned: <reason>";
    public List<String> stealthBanKickMessages = new ArrayList<>(defaultStealthBanKickMessages());

    public static List<String> defaultStealthBanKickMessages() {
      return List.of(
          "Internal Exception: java.net.SocketException: Connection reset",
          "Disconnected",
          "Failed to connect to server",
          "Invalid Session (Try restarting your game)",
          "Failed to verify username!",
          "Connection lost",
          "Timed out"
      );
    }
  }

  public static final class Whitelist {
    public boolean enabled = false;
    public String bind = "127.0.0.1"; // localhost-only; cloudflared reaches it locally
    public int port = 8081;
    public String baseUrl = "http://127.0.0.1:8081";
    public String kickMessage = "You are not whitelisted. Join our Discord ( <url> ) and run /link <code>";
    public int codeLength = 6;
    public int codeTtlSeconds = 900;
    public String dataFile = "network-whitelist.yml";
    public boolean allowVanillaBypass = true;
    public String pageTitle = "Network Access";
    public String pageSubtitle = "Enter the code shown in-game to whitelist your account.";
    public String successMessage = "Success! You are now whitelisted. You may rejoin the server.";
    public String failureMessage = "Invalid or expired code. Rejoin in-game to get a new one.";
    public String buttonText = "Verify & Whitelist";
    // Redemption brute-force throttle (per client IP, sliding window).
    public int maxAttempts = 10;
    public int windowSeconds = 300;
    public String rateLimitedMessage = "Too many attempts. Please wait a few minutes and try again.";
  }

  /** Discord bot that replaces the whitelist website: members run /link|/whitelist &lt;code&gt;. */
  public static final class Discord {
    public boolean enabled = false;
    public String guildId = "";   // Discord server (guild) id; slash commands register here for instant visibility
    public String invite = "";    // invite URL shown in the in-game kick message (<url> placeholder)
    public String linkSuccess = "Linked! You are now whitelisted — rejoin the Minecraft server.";
    public String linkFailure = "That code is invalid or expired. Rejoin Minecraft to get a fresh code.";
    // The bot token is read from the SM_DISCORD_TOKEN environment variable, never from this file.
  }

  public static final class Maps {
    public boolean enabled = false;
    public String bind = "127.0.0.1"; // localhost-only; cloudflared reaches it locally
    public int port = 8090;
    public String pageTitle = "Merp Network Maps";
    public List<MapTab> tabs = new ArrayList<>();
  }

  public static final class MapTab {
    public String label;
    public String path;    // same-origin path segment, e.g. "smp" -> served at /smp/
    /** Shows a "coming soon" page instead of a map. The backend isn't used. */
    public Boolean comingSoon = false;
    public String backend; // local Dynmap base to proxy to, e.g. "http://127.0.0.1:8124"
  }

  public static final class ForcedHost {
    /** Managed server name Velocity routes this host to. */
    public String server;
    /** Optional MOTD overrides for this host; falls back to global MOTD when null. */
    public Motd motd;
    /** Optional kick message when start-on-join kicks the player. */
    public String kickMessage;
  }

  public static final class Moderation {
    public boolean enabled = true;
    public String dataFile = "moderation.yml";
  }

  public static final class AutoIpBan {
    public boolean enabled = false;
    public boolean dryRun = false;
    public int banMinutes = 60;
    public String reasonPrefix = "Auto-ban";
    public java.util.List<String> trustedIps = new java.util.ArrayList<>();
    public java.util.List<String> trustedCidrs = new java.util.ArrayList<>();
    public AutoThresholds thresholds = new AutoThresholds();
  }

  public static final class AutoThresholds {
    public Threshold connections = new Threshold();
    public Threshold pings = new Threshold();
    public Threshold badUsernames = new Threshold();
  }

  public static final class Threshold {
    public int limit = 0;
    public int windowSeconds = 0;
  }

  public static final class Compatibility {
    public ServerBridgeCompatibility serverBridge = new ServerBridgeCompatibility();
    public CraftyCompatibility crafty = new CraftyCompatibility();
  }

  public static final class ServerBridgeCompatibility {
    public boolean enabled = false;
  }

  public static final class CraftyCompatibility {
    /**
     * When true, an external manager (Crafty Controller) owns the backend processes.
     * ServerManager then stops starting/stopping/restarting backends and determines whether a
     * server is "up" by pinging it, instead of by a process handle it owns. Whitelist, the login
     * webpage, bans/moderation, MOTD and forced-host routing are unaffected.
     */
    public boolean enabled = false;
  }

  public static Config loadOrCreateDefault(Path path, Logger log) throws Exception {
    if (!Files.exists(path)) {
      final String defaultYaml = """
        kickMessage: "Server Starting"
        startupGraceSeconds: 15
        stopGraceSeconds: 60
        reconnectWindowSeconds: 60
        motd:
          offline:  "<gray>Your Network</gray> <gray>- <white><server></white></gray>"
          offline2: "<red><bold>Server Offline - Join to Start</bold></red>"
          starting: "<yellow><bold>Server Starting</bold></yellow> <white><server></white>"
          starting2: "<gray>Please wait...</gray>"
          online:   "<gray>Your Network</gray> <gray>- <white><server></white></gray>"
          online2:  "<green><bold>Server Online</bold></green>"
        serverMenu:
          # Reskins /server (replaces Velocity's built-in). All values are MiniMessage.
          # enabled toggle needs a proxy restart; everything else is live on /sm reload.
          enabled: true
          header:  "Servers:"
          footer:  "Click a server to join it."
          entry:   "- <server>, <state>, <count> online, <version>"
          # <version> is filled from the backend's last ping (blank when offline/unknown).
          version: "<version>"
          stateOnline:  "on"
          stateOffline: "asleep"
          tooltipHeader: "<server>: <count> online"
          tooltipPlayer: "- <player>"
          tooltipEmpty:  "Nobody's on."
          tooltipMore:   "and <count> more"
          tooltipMaxPlayers: 15
          showOffline: true
        messages:
          startingQueued: "Starting <server>... You'll be sent automatically."
          startFailed:    "<dark_red>Failed to start <white><server></white>. Try again.</dark_red>"
          readySending:   "<server> is ready. Sending you now..."
          timeout:        "<dark_red><white><server></white> didn't come up in time.</dark_red>"
          unknownServer:  "<dark_red>Unknown server <white><server></white>.</dark_red>"
          noPermission:   "<dark_red>You don't have permission to do that.</dark_red>"
          usage:          "Usage: /sm start|stop|status|hold|updateplugins|preference ..."
          helpHeader:     "ServerManager commands:"
          holdUsage:      "Usage: /sm hold <server> <duration|forever|clear>"
          updatePluginsUsage: "Usage: /sm updateplugins <server> <waiting>"
          updatePluginsBusy: "<dark_red>Another plugin update workflow is already running.</dark_red>"
          updatePluginsPreparing: "Starting <waiting> before restarting <server>..."
          updatePluginsMoving: "<waiting> is ready. Moving all players before restarting <server>..."
          updatePluginsRestarting: "Restarting <server> now..."
          updatePluginsReturning: "<server> is back online. Sending players there now..."
          updatePluginsComplete: "Plugin update flow complete. Players were returned to <server>."
          updatePluginsFailed: "<dark_red>Plugin update flow failed: <white><reason></white></dark_red>"
          updatePluginsSameServer: "<dark_red><white><server></white> and <white><waiting></white> must be different servers.</dark_red>"
          updatePluginsPlayerWaiting: "Plugin updates are in progress. Sending you to <waiting>..."
          updatePluginsPlayerReturning: "Plugin updates finished. Sending you to <server>..."
          holdSet:        "<server> will stay online for the next <duration>."
          holdStatus:     "<server> hold remaining: <duration>."
          holdCleared:    "Hold cleared for <server>."
          holdNotActive:  "<dark_red><white><server></white> is not currently held.</dark_red>"
          holdInvalidDuration: "<dark_red>Unknown duration '<white><duration></white>'.</dark_red>"
          holdStatusSuffix: "(hold: <duration>)"
          holdRestartWarning1m: "<server> will restart in 1 minute."
          holdRestartWarning5s: "<server> will restart in 5 seconds."
          holdRestartNow: "<server> is restarting now..."
          reloadSuccess:  "ServerManager reloaded successfully."
          reloadFailed:   "<dark_red>Reload failed. Check console for details.</dark_red>"
          notWhitelistedBackend: "<dark_red>You are not whitelisted on <white><server></white>.</dark_red>"
          comingSoon: "<server> is coming soon."
          started:        "Started <server>."
          alreadyRunning: "<dark_red><white><server></white> is already running.</dark_red>"
          stopped:        "Stopped <server>."
          stopKick:       "<server> is stopping. Please rejoin later."
          alreadyStopped: "<dark_red><white><server></white> is not running.</dark_red>"
          statusHeader:   "Managed servers:"
          statusLine:     "<server>: <state>"
          stateOnline:    "online"
          stateOffline:   "offline"
          bannedMessage:  "You are banned.<newline>Reason: <reason><newline>Expires: <expiry>"
          mutedMessage:   "You are muted.<newline>Reason: <reason><newline>Expires: <expiry>"
          kickedMessage:  "You were kicked.<newline>Reason: <reason>"
          warnMessage:    "You have been warned: <reason>"
          stealthBanKickMessages:
            - "Internal Exception: java.net.SocketException: Connection reset"
            - "Disconnected"
            - "Failed to connect to server"
            - "Invalid Session (Try restarting your game)"
            - "Failed to verify username!"
            - "Connection lost"
            - "Timed out"
        servers:
          lobby:
            startOnJoin: true
            workingDir: "../lobby"
            startCommand: "./start.sh"
            stopCommand: "stop"
            logToFile: true
            logFile: "logs/proxy-managed-lobby.log"
            vanillaWhitelistBypassesNetwork: true
            mirrorNetworkWhitelist: true
            autoRestartHoldTime: "05:00"
            openConsoleWindow: false
          survival:
            startOnJoin: false
            workingDir: "../survival"
            startCommand: "./start.sh"
            stopCommand: "stop"
            logToFile: true
            logFile: "logs/proxy-managed-survival.log"
            vanillaWhitelistBypassesNetwork: false
            mirrorNetworkWhitelist: false
            autoRestartHoldTime: ""
            openConsoleWindow: false
        whitelist:
          enabled: false
          bind: "127.0.0.1"
          port: 8081
          baseUrl: "http://127.0.0.1:8081"
          kickMessage: "You are not whitelisted. Join our Discord ( <url> ) and run /link <code>"
          codeLength: 6
          codeTtlSeconds: 900
          dataFile: "network-whitelist.yml"
          allowVanillaBypass: true
          pageTitle: "Network Access"
          pageSubtitle: "Enter the code shown in-game to whitelist your account."
          successMessage: "Success! You are now whitelisted. You may rejoin the server."
          failureMessage: "Invalid or expired code. Rejoin in-game to get a new one."
          buttonText: "Verify & Whitelist"
          maxAttempts: 10
          windowSeconds: 300
          rateLimitedMessage: "Too many attempts. Please wait a few minutes and try again."
        maps:
          enabled: false
          bind: "127.0.0.1"
          port: 8090
          pageTitle: "Merp Network Maps"
          tabs:
            - { label: "SMP",  path: "smp",  backend: "http://127.0.0.1:8124" }
            - { label: "SMP2", path: "smp2", backend: "http://127.0.0.1:8123" }
        discord:
          enabled: false
          guildId: ""
          invite: ""
          linkSuccess: "Linked! You are now whitelisted — rejoin the Minecraft server."
          linkFailure: "That code is invalid or expired. Rejoin Minecraft to get a fresh code."
        moderation:
          enabled: true
          dataFile: "moderation.yml"
        autoIpBan:
          enabled: false
          dryRun: false
          banMinutes: 60
          reasonPrefix: "Auto-ban"
          trustedIps: []
          trustedCidrs: []
          thresholds:
            connections: { limit: 10, windowSeconds: 10 }
            pings:       { limit: 15, windowSeconds: 10 }
            badUsernames: { limit: 5,  windowSeconds: 60 }
        compatibility:
          serverBridge:
            enabled: false
          crafty:
            # true => Crafty Controller owns the backend processes. ServerManager will not
            # start/stop/restart backends and decides "online" by pinging them. Whitelist,
            # login webpage, bans/moderation, MOTD and forced-host routing keep working.
            enabled: false
        forcedHosts: {}
        """;
      Files.createDirectories(path.getParent());
      Files.writeString(path, defaultYaml, StandardCharsets.UTF_8);
      log.info("Wrote default config to {}", path.toString().replace('\\','/'));
    }

    // Load with plain SnakeYAML; strip any legacy "!!" header if present.
    Yaml yaml = new Yaml();
    String raw = Files.readString(path, StandardCharsets.UTF_8);
    String trimmed = raw.stripLeading();
    if (trimmed.startsWith("!!")) {
      int nl = raw.indexOf('\n');
      String cleaned = (nl >= 0) ? raw.substring(nl + 1) : "";
      Files.writeString(path, cleaned, StandardCharsets.UTF_8);
      log.warn("Removed legacy YAML tag header from {}", path.getFileName());
      raw = cleaned;
    }

    Config cfg = yaml.loadAs(raw, Config.class);
    if (cfg == null) throw new IllegalStateException("Config is empty or invalid: " + path);

    if (cfg.servers == null || cfg.servers.isEmpty())
      throw new IllegalStateException("Define at least one server under 'servers:' in config.yml");

    if (cfg.primaryServerName() == null)
      throw new IllegalStateException("Exactly one server must have startOnJoin: true");

    if (cfg.motd == null) cfg.motd = new Motd();
    if (cfg.serverMenu == null) cfg.serverMenu = new ServerMenu();
    if (cfg.serverMenu.descriptions == null) cfg.serverMenu.descriptions = new LinkedHashMap<>();
    if (cfg.joinChoices == null) cfg.joinChoices = new ArrayList<>();
    if (cfg.messages == null) cfg.messages = new Messages();
    if (cfg.messages.stealthBanKickMessages == null || cfg.messages.stealthBanKickMessages.isEmpty()) {
      cfg.messages.stealthBanKickMessages = new ArrayList<>(Messages.defaultStealthBanKickMessages());
    }
    if (cfg.whitelist == null) cfg.whitelist = new Whitelist();
    if (cfg.maps == null) cfg.maps = new Maps();
    if (cfg.maps.tabs == null) cfg.maps.tabs = new ArrayList<>();
    if (cfg.moderation == null) cfg.moderation = new Moderation();
    if (cfg.autoIpBan == null) cfg.autoIpBan = new AutoIpBan();
    if (cfg.autoIpBan.thresholds == null) cfg.autoIpBan.thresholds = new AutoThresholds();
    if (cfg.autoIpBan.thresholds.connections == null) cfg.autoIpBan.thresholds.connections = new Threshold();
    if (cfg.autoIpBan.thresholds.pings == null) cfg.autoIpBan.thresholds.pings = new Threshold();
    if (cfg.autoIpBan.thresholds.badUsernames == null) cfg.autoIpBan.thresholds.badUsernames = new Threshold();
    if (cfg.compatibility == null) cfg.compatibility = new Compatibility();
    if (cfg.compatibility.serverBridge == null) cfg.compatibility.serverBridge = new ServerBridgeCompatibility();
    if (cfg.compatibility.crafty == null) cfg.compatibility.crafty = new CraftyCompatibility();
    if (cfg.discord == null) cfg.discord = new Discord();
    if (cfg.forcedHosts == null) cfg.forcedHosts = new LinkedHashMap<>();

    if (cfg.startupGraceSeconds < 0) cfg.startupGraceSeconds = 0;
    if (cfg.stopGraceSeconds < 0) cfg.stopGraceSeconds = 0;
    if (cfg.reconnectWindowSeconds < 0) cfg.reconnectWindowSeconds = 0;
    if (cfg.whitelist.codeLength < 4) cfg.whitelist.codeLength = 4;
    if (cfg.whitelist.codeTtlSeconds < 60) cfg.whitelist.codeTtlSeconds = 60;
    if (cfg.whitelist.maxAttempts < 1) cfg.whitelist.maxAttempts = 1;
    if (cfg.whitelist.windowSeconds < 1) cfg.whitelist.windowSeconds = 1;

    return cfg;
  }

  public String primaryServerName() {
    String primary = null;
    for (var e : servers.entrySet()) {
      if (Boolean.TRUE.equals(e.getValue().startOnJoin)) {
        if (primary != null) return null; // more than one -> invalid
        primary = e.getKey();
      }
    }
    return primary;
  }
}
