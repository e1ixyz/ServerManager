package dev.e1ixyz.servermanager.commands;

import dev.e1ixyz.servermanager.Config;
import dev.e1ixyz.servermanager.Vanished;
import dev.e1ixyz.servermanager.moderation.ModerationService;
import dev.e1ixyz.servermanager.whitelist.WhitelistService;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.slf4j.Logger;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Standalone moderation commands: ban, ipban, unban, mute, unmute, warn and list views.
 */
public final class ModerationCommands implements SimpleCommand {
  private static final MiniMessage MINI = MiniMessage.miniMessage();
  private static final Pattern DURATION_TOKEN = Pattern.compile("(?i)(\\d+)([dhms]?)");
  private static final List<String> FOREVER = List.of("forever", "permanent", "perm", "infinite", "indefinite");
  private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
  private final ProxyServer proxy;
  private volatile Config cfg;
  private volatile ModerationService moderation;
  private volatile WhitelistService whitelist;
  private final Logger log;
  private StaffMenu staff;

  public ModerationCommands(ProxyServer proxy, Config cfg, ModerationService moderation, WhitelistService whitelist, Logger log) {
    this.proxy = proxy;
    this.cfg = cfg;
    this.moderation = moderation;
    this.whitelist = whitelist;
    this.log = log;
  }

  public void updateState(Config cfg, ModerationService moderation, WhitelistService whitelist) {
    this.cfg = cfg;
    this.moderation = moderation;
    this.whitelist = whitelist;
  }

  /** With it, /banlist and /mutelist are menus for players. */
  public void setStaffMenu(StaffMenu staff) { this.staff = staff; }

  /** Takes back a ban or mute from the staff menu. False if they may not, or it's gone already. */
  boolean lift(Player by, ModerationService.Entry entry) {
    boolean mute = entry.type() == ModerationService.Type.MUTE;
    if (!has(by, mute ? "servermanager.moderation.unmute" : "servermanager.moderation.unban")) return false;
    try {
      if (!(mute ? moderation.unmute(entry.uuid()) : moderation.unban(entry.uuid(), entry.ip()))) return false;
    } catch (IOException ex) {
      log.error("Failed to lift a ban or mute", ex);
      return false;
    }
    moderation.history().add(mute ? "unmute" : "unban", entry.uuid(), displayName(entry), null, nameOf(by), 0);
    return true;
  }

  @Override
  public void execute(Invocation inv) {
    CommandSource src = inv.source();
    String alias = inv.alias().toLowerCase(Locale.ROOT);
    String[] args = inv.arguments();

    if (moderation == null || !moderation.enabled()) {
      src.sendMessage(Component.text("Moderation is disabled in config."));
      return;
    }

    switch (alias) {
      case "ban" -> handleBan(src, args);
      case "stealthban" -> handleStealthBan(src, args);
      case "ipban" -> handleIpBan(src, args);
      case "unban" -> handleUnban(src, args);
      case "mute" -> handleMute(src, args);
      case "unmute" -> handleUnmute(src, args);
      case "warn" -> handleWarn(src, args);
      case "kick" -> handleKick(src, args);
      case "banlist" -> { if (!menu(src, args, "bans")) handleList(src, moderation.bans(), "banlist", args); }
      case "mutelist" -> { if (!menu(src, args, "mutes")) handleList(src, moderation.mutes(), "mutelist", args); }
      default -> src.sendMessage(Component.text("Unknown moderation command."));
    }
  }

  @Override
  public List<String> suggest(Invocation inv) {
    String alias = inv.alias().toLowerCase(Locale.ROOT);
    String[] args = inv.arguments();
    if (moderation == null || !moderation.enabled()) return List.of();

    return switch (alias) {
      case "ban", "stealthban", "ipban", "mute", "unmute", "warn", "kick", "unban" -> suggestPlayers(inv.source(), args);
      case "banlist", "mutelist" -> List.of();
      default -> List.of();
    };
  }

  private boolean menu(CommandSource src, String[] args, String page) {
    return staff != null && args.length == 0 && src instanceof Player player && has(src, "servermanager.moderation.view", "servermanager.moderation.ban") && staff.open(player, page);
  }

  private void handleBan(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.ban")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /ban <player> [duration] [reason]"));
      return;
    }
    Target target = resolveTarget(args[0]);
    if (target.uuid == null) {
      src.sendMessage(Component.text("Player must be online or a valid UUID."));
      return;
    }
    ParsedAction parsed = parseDurationAndReason(args, 1, "Banned by " + nameOf(src));
    if (parsed.invalid) {
      src.sendMessage(Component.text("Invalid duration. Use values like 30m, 2h, 1d, or forever."));
      return;
    }
    long expiresAt = parsed.durationSeconds <= 0 ? 0 : System.currentTimeMillis() + parsed.durationSeconds * 1000L;
    try {
      moderation.banUuid(target.uuid, target.name(), parsed.reason, nameOf(src), expiresAt);
    } catch (IOException ex) {
      log.error("Failed to ban player", ex);
      src.sendMessage(Component.text("Failed to update ban list: " + ex.getMessage()));
      return;
    }
    moderation.history().add("ban", target.uuid, target.display(), parsed.reason, nameOf(src), expiresAt);
    proxy.getPlayer(target.uuid).ifPresent(p -> p.disconnect(
        moderationMessage(cfg.messages.bannedMessage, p.getUsername(), parsed.reason, expiresAt)));
    src.sendMessage(Component.text("Banned " + target.display() + suffix(expiresAt) + reasonSuffix(parsed.reason)));
  }

  private void handleStealthBan(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.stealthban", "servermanager.moderation.ban")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /stealthban <player> [duration] [reason]"));
      return;
    }
    Target target = resolveTarget(args[0]);
    if (target.uuid == null) {
      src.sendMessage(Component.text("Player must be online or a valid UUID."));
      return;
    }
    ParsedAction parsed = parseDurationAndReason(args, 1, "Banned by " + nameOf(src));
    if (parsed.invalid) {
      src.sendMessage(Component.text("Invalid duration. Use values like 30m, 2h, 1d, or forever."));
      return;
    }
    long expiresAt = parsed.durationSeconds <= 0 ? 0 : System.currentTimeMillis() + parsed.durationSeconds * 1000L;
    try {
      moderation.banUuid(target.uuid, target.name(), parsed.reason, nameOf(src), expiresAt, ModerationService.Type.STEALTH_BAN);
    } catch (IOException ex) {
      log.error("Failed to stealth-ban player", ex);
      src.sendMessage(Component.text("Failed to update ban list: " + ex.getMessage()));
      return;
    }
    moderation.history().add("stealthban", target.uuid, target.display(), parsed.reason, nameOf(src), expiresAt);
    proxy.getPlayer(target.uuid).ifPresent(p -> p.disconnect(Component.text(randomStealthKickMessage())));
    src.sendMessage(Component.text("Stealth-banned " + target.display() + suffix(expiresAt) + reasonSuffix(parsed.reason)));
  }

  private void handleIpBan(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.ipban")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /ipban <player|ip> [duration] [reason]"));
      return;
    }
    Target target = resolveTarget(args[0]);
    String ip = target.ip;
    if (ip == null && looksLikeIp(args[0])) ip = args[0];
    if (ip == null) {
      src.sendMessage(Component.text("Provide an IP or an online player."));
      return;
    }
    ParsedAction parsed = parseDurationAndReason(args, 1, "IP banned by " + nameOf(src));
    if (parsed.invalid) {
      src.sendMessage(Component.text("Invalid duration. Use values like 30m, 2h, 1d, or forever."));
      return;
    }
    long expiresAt = parsed.durationSeconds <= 0 ? 0 : System.currentTimeMillis() + parsed.durationSeconds * 1000L;
    try {
      moderation.banIp(ip, parsed.reason, nameOf(src), expiresAt);
    } catch (IOException ex) {
      log.error("Failed to ip-ban", ex);
      src.sendMessage(Component.text("Failed to update ban list: " + ex.getMessage()));
      return;
    }
    moderation.history().add("ipban", target.uuid, target.uuid != null ? target.display() : ip, parsed.reason, nameOf(src), expiresAt);
    if (target.uuid != null) {
      proxy.getPlayer(target.uuid).ifPresent(p -> p.disconnect(
          moderationMessage(cfg.messages.bannedMessage, p.getUsername(), parsed.reason, expiresAt)));
    }
    src.sendMessage(Component.text("IP banned " + ip + suffix(expiresAt) + reasonSuffix(parsed.reason)));
  }

  private void handleUnban(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.unban")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /unban <player|ip>"));
      return;
    }
    Target target = resolveTarget(args[0]);
    String ip = target.ip;
    UUID uuid = target.uuid != null ? target.uuid : parseUuid(args[0]);
    if (ip == null && looksLikeIp(args[0])) {
      ip = args[0];
    }

    // Fallback: match by name in stored bans
    ModerationService.Entry banByName = (uuid == null) ? moderation.findBanByName(args[0]) : null;
    if (banByName != null) {
      uuid = banByName.uuid();
      ip = banByName.ip();
      target = new Target(uuid, banByName.name(), ip);
    }

    if (uuid == null && ip == null) {
      src.sendMessage(Component.text("No matching ban found for that player/IP."));
      return;
    }
    boolean changed;
    try {
      changed = moderation.unban(uuid, ip);
    } catch (IOException ex) {
      log.error("Failed to unban", ex);
      src.sendMessage(Component.text("Failed to update ban list: " + ex.getMessage()));
      return;
    }
    if (!changed) {
      src.sendMessage(Component.text("No matching ban found for that player/IP."));
      return;
    }
    moderation.history().add("unban", uuid, target.name() != null ? target.name() : ip, null, nameOf(src), 0);
    src.sendMessage(Component.text("Unbanned " + (target.name() != null ? target.name() : (ip != null ? ip : "unknown"))));
  }

  private void handleMute(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.mute")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /mute <player> [duration] [reason]"));
      return;
    }
    Target target = resolveTarget(args[0]);
    if (target.uuid == null) {
      src.sendMessage(Component.text("Player must be online or a valid UUID."));
      return;
    }
    ParsedAction parsed = parseDurationAndReason(args, 1, "Muted by " + nameOf(src));
    if (parsed.invalid) {
      src.sendMessage(Component.text("Invalid duration. Use values like 30m, 2h, 1d, or forever."));
      return;
    }
    long expiresAt = parsed.durationSeconds <= 0 ? 0 : System.currentTimeMillis() + parsed.durationSeconds * 1000L;
    try {
      moderation.mute(target.uuid, target.name(), parsed.reason, nameOf(src), expiresAt);
    } catch (IOException ex) {
      log.error("Failed to mute", ex);
      src.sendMessage(Component.text("Failed to update mute list: " + ex.getMessage()));
      return;
    }
    moderation.history().add("mute", target.uuid, target.display(), parsed.reason, nameOf(src), expiresAt);
    proxy.getPlayer(target.uuid).ifPresent(p -> p.sendMessage(
        moderationMessage(cfg.messages.mutedMessage, p.getUsername(), parsed.reason, expiresAt)));
    src.sendMessage(Component.text("Muted " + target.display() + suffix(expiresAt) + reasonSuffix(parsed.reason)));
  }

  private void handleUnmute(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.unmute")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /unmute <player>"));
      return;
    }
    Target target = resolveTarget(args[0]);
    ModerationService.Entry muteByName = moderation.findMuteByName(args[0]);
    if (muteByName != null && target.uuid == null) {
      target = new Target(muteByName.uuid(), muteByName.name(), muteByName.ip());
    }
    if (target.uuid == null) {
      src.sendMessage(Component.text("No active mute found for that player."));
      return;
    }
    boolean changed;
    try {
      changed = moderation.unmute(target.uuid);
    } catch (IOException ex) {
      log.error("Failed to unmute", ex);
      src.sendMessage(Component.text("Failed to update mute list: " + ex.getMessage()));
      return;
    }
    if (!changed) {
      src.sendMessage(Component.text("No active mute found for that player."));
      return;
    }
    moderation.history().add("unmute", target.uuid, target.display(), null, nameOf(src), 0);
    src.sendMessage(Component.text("Unmuted " + target.display()));
  }

  private void handleWarn(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.warn")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /warn <player> [reason]"));
      return;
    }
    Target target = resolveTarget(args[0]);
    if (target.uuid == null) {
      src.sendMessage(Component.text("Player must be online or a valid UUID."));
      return;
    }
    String reason = args.length >= 2 ? joinArgs(args, 1) : "Warned by " + nameOf(src);
    moderation.history().add("warn", target.uuid, target.display(), reason, nameOf(src), 0);
    proxy.getPlayer(target.uuid).ifPresent(p -> p.sendMessage(
        moderationMessage(cfg.messages.warnMessage, p.getUsername(), reason, 0)));
    src.sendMessage(Component.text("Warned " + target.display() + reasonSuffix(reason)));
  }

  private void handleKick(CommandSource src, String[] args) {
    if (!has(src, "servermanager.moderation.kick", "servermanager.moderation.ban")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (args.length < 1) {
      src.sendMessage(Component.text("Usage: /kick <player> [reason]"));
      return;
    }
    Player target = proxy.getPlayer(args[0]).orElse(null);
    if (target == null) {
      src.sendMessage(Component.text("Player must be online."));
      return;
    }
    String reason = args.length >= 2 ? joinArgs(args, 1) : "Kicked by " + nameOf(src);
    moderation.history().add("kick", target.getUniqueId(), target.getUsername(), reason, nameOf(src), 0);
    target.disconnect(moderationMessage(cfg.messages.kickedMessage, target.getUsername(), reason, 0));
    log.info("{} kicked {}: {}", nameOf(src), target.getUsername(), reason);
    src.sendMessage(Component.text("Kicked " + target.getUsername() + reasonSuffix(reason)));
  }

  private void handleList(CommandSource src, List<ModerationService.Entry> entries, String alias, String[] args) {
    if (!has(src, "servermanager.moderation.view", "servermanager.moderation.ban")) {
      src.sendMessage(Component.text("You don't have permission."));
      return;
    }
    if (entries.isEmpty()) {
      src.sendMessage(Component.text(alias + ": none."));
      return;
    }

    // detail view: /banlist detail <index>
    if (args.length >= 2 && "detail".equalsIgnoreCase(args[0])) {
      int idx = parseIntSafe(args[1]) - 1;
      if (idx < 0 || idx >= entries.size()) {
        src.sendMessage(Component.text("No entry at that position."));
        return;
      }
      sendDetail(src, entries.get(idx), alias, idx + 1);
      return;
    }

    int perPage = 10;
    int page = parsePageArg(args);
    int totalPages = Math.max(1, (int) Math.ceil(entries.size() / (double) perPage));
    page = Math.max(1, Math.min(totalPages, page));
    int start = (page - 1) * perPage;
    int end = Math.min(entries.size(), start + perPage);
    src.sendMessage(Component.text(alias + " (page " + page + "/" + totalPages + ", " + entries.size() + " total):"));
    for (int i = start; i < end; i++) {
      ModerationService.Entry e = entries.get(i);
      String who = displayName(e);
      String expiry = e.expiresAt() > 0 ? "expires in " + formatDuration(secondsUntil(e.expiresAt())) : "permanent";
      Component details = Component.text("[details]")
          .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/" + alias + " detail " + (i + 1)))
          .hoverEvent(Component.text("Click to show details for " + who));
      src.sendMessage(Component.text((i + 1) + ") " + who + " (" + expiry + ") ").append(details));
    }
    if (entries.size() > end) {
      src.sendMessage(Component.text("Use /" + alias + " " + (page + 1) + " for more."));
    }
  }

  private Component moderationMessage(String template, String player, String reason, long expiresAt) {
    String expiry = expiresAt > 0 ? formatDuration(secondsUntil(expiresAt)) : "never";
    String t = normalize(template);
    return MINI.deserialize(t,
        Placeholder.unparsed("player", player == null ? "" : player),
        Placeholder.unparsed("reason", reason == null ? "" : reason),
        Placeholder.unparsed("expiry", expiry));
  }

  private ParsedAction parseDurationAndReason(String[] args, int offset, String defaultReason) {
    if (args.length <= offset) {
      return new ParsedAction(0, defaultReason, false);
    }
    String token = args[offset];
    long duration = parseDurationSeconds(token);
    boolean invalid = false;
    int reasonStart = offset;
    if (duration > 0 || isForever(token)) {
      if (isForever(token)) duration = 0;
      reasonStart = offset + 1;
    } else {
      // If this token looks like a duration typo (e.g. "10x"), reject it.
      if (duration < 0 && looksLikeDurationToken(token)) invalid = true;
      duration = 0;
    }
    String reason = (args.length > reasonStart) ? joinArgs(args, reasonStart) : defaultReason;
    return new ParsedAction(duration, reason, invalid);
  }

  private boolean looksLikeDurationToken(String token) {
    if (token == null) return false;
    String trimmed = token.trim();
    if (trimmed.isEmpty()) return false;
    return Character.isDigit(trimmed.charAt(0));
  }

  private record ParsedAction(long durationSeconds, String reason, boolean invalid) {}

  private Target resolveTarget(String raw) {
    UUID uuid = parseUuid(raw);
    String ip = null;
    String name = null;
    var onlineByName = proxy.getPlayer(raw);
    if (onlineByName.isPresent()) {
      var p = onlineByName.get();
      uuid = p.getUniqueId();
      name = p.getUsername();
      ip = remoteIp(p);
    } else if (whitelist != null) {
      var entry = whitelist.lookup(null, raw);
      if (entry.isPresent()) {
        uuid = entry.get().uuid();
        name = entry.get().lastKnownName();
      }
    }
    return new Target(uuid, name, ip);
  }

  private UUID parseUuid(String raw) {
    if (raw == null) return null;
    String trimmed = raw.trim();
    try {
      return UUID.fromString(trimmed);
    } catch (IllegalArgumentException ignored) {
      String digits = trimmed.replace("-", "");
      if (digits.length() != 32) return null;
      try {
        return UUID.fromString(digits.replaceFirst(
            "([0-9a-fA-F]{8})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{4})([0-9a-fA-F]{12})",
            "$1-$2-$3-$4-$5"));
      } catch (IllegalArgumentException ignored2) {
        return null;
      }
    }
  }

  private boolean isForever(String raw) {
    if (raw == null) return false;
    for (String kw : FOREVER) {
      if (kw.equalsIgnoreCase(raw)) return true;
    }
    return false;
  }

  private long secondsUntil(long millisEpoch) {
    long now = System.currentTimeMillis();
    if (millisEpoch <= now) return 0L;
    return (millisEpoch - now) / 1000L;
  }

  private static String nameOf(CommandSource src) {
    return (src instanceof Player p) ? p.getUsername() : "CONSOLE";
  }

  static boolean has(CommandSource src, String... perms) {
    if (!(src instanceof Player)) return true;
    for (String perm : perms) {
      if (perm != null && src.hasPermission(perm)) return true;
    }
    return false;
  }

  private String joinArgs(String[] args, int from) {
    if (args == null || from >= args.length) return "";
    StringBuilder sb = new StringBuilder();
    for (int i = from; i < args.length; i++) {
      if (i > from) sb.append(' ');
      sb.append(args[i]);
    }
    return sb.toString();
  }

  private List<String> suggestPlayers(CommandSource source, String[] args) {
    if (args.length == 0) return List.of();
    String partial = args[args.length - 1];
    List<String> matches = new ArrayList<>();
    for (Player p : Vanished.seenBy(proxy, source, proxy.getAllPlayers())) {
      if (p.getUsername().toLowerCase(Locale.ROOT).startsWith(partial.toLowerCase(Locale.ROOT))) {
        matches.add(p.getUsername());
      }
    }
    matches.sort(String.CASE_INSENSITIVE_ORDER);
    return matches;
  }

  private long parseDurationSeconds(String raw) {
    if (raw == null) return -1;
    String trimmed = raw.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    if (trimmed.isEmpty()) return -1;
    if (isForever(trimmed)) return 0L;

    Matcher matcher = DURATION_TOKEN.matcher(trimmed);
    int index = 0;
    long total = 0L;
    while (matcher.find()) {
      if (matcher.start() != index) return -1;
      index = matcher.end();

      long value = Long.parseLong(matcher.group(1));
      String unitGroup = matcher.group(2);
      char unit = unitGroup == null || unitGroup.isEmpty() ? 'm' : unitGroup.charAt(0);
      long multiplier = switch (Character.toLowerCase(unit)) {
        case 'd' -> 86400L;
        case 'h' -> 3600L;
        case 'm' -> 60L;
        case 's' -> 1L;
        default -> -1L;
      };
      if (multiplier <= 0L) return -1;

      if (value > Long.MAX_VALUE / multiplier) {
        total = Long.MAX_VALUE;
        continue;
      }
      long add = value * multiplier;
      if (Long.MAX_VALUE - total < add) {
        total = Long.MAX_VALUE;
      } else {
        total += add;
      }
    }

    if (index != trimmed.length()) return -1;
    if (total < 0L) return -1;
    return total;
  }

  private String formatDuration(long seconds) {
    if (seconds <= 0L) return "never";
    long remaining = seconds;
    long days = remaining / 86400L;
    remaining %= 86400L;
    long hours = remaining / 3600L;
    remaining %= 3600L;
    long minutes = remaining / 60L;
    long secs = remaining % 60L;

    StringBuilder sb = new StringBuilder();
    appendUnit(sb, days, 'd');
    appendUnit(sb, hours, 'h');
    appendUnit(sb, minutes, 'm');
    if (sb.length() == 0 || days == 0 && hours == 0 && minutes == 0) {
      appendUnit(sb, secs, 's');
    } else if (secs > 0) {
      appendUnit(sb, secs, 's');
    }
    return sb.toString().trim();
  }

  private void appendUnit(StringBuilder sb, long value, char suffix) {
    if (value <= 0) return;
    if (sb.length() > 0) sb.append(' ');
    sb.append(value).append(suffix);
  }

  private boolean looksLikeIp(String raw) {
    if (raw == null) return false;
    return raw.contains(".") || raw.contains(":");
  }

  private String remoteIp(Player player) {
    try {
      var addr = player.getRemoteAddress();
      if (addr instanceof InetSocketAddress) {
        InetSocketAddress inet = (InetSocketAddress) addr;
        if (inet.getAddress() != null) {
          return inet.getAddress().getHostAddress();
        }
      }
    } catch (Exception ignored) {}
    return null;
  }

  String displayName(ModerationService.Entry e) {
    if (e.name() != null && !e.name().isBlank()) return e.name();
    if (e.uuid() != null) {
      var online = proxy.getPlayer(e.uuid());
      if (online.isPresent()) return online.get().getUsername();
      if (whitelist != null) {
        var wl = whitelist.lookup(e.uuid(), null);
        if (wl.isPresent() && wl.get().lastKnownName() != null) return wl.get().lastKnownName();
      }
      return e.uuid().toString();
    }
    if (e.ip() != null) return e.ip();
    return "unknown";
  }

  private void sendDetail(CommandSource src, ModerationService.Entry e, String alias, int index) {
    String who = displayName(e);
    String type = e.type().name().toLowerCase(Locale.ROOT);
    String reason = e.reason() == null ? "none" : e.reason();
    String actor = e.actor() == null ? "unknown" : e.actor();
    String created = TS.format(Instant.ofEpochMilli(e.createdAt()));
    String expires = e.expiresAt() > 0 ? TS.format(Instant.ofEpochMilli(e.expiresAt())) + " (in " + formatDuration(secondsUntil(e.expiresAt())) + ")" : "never";
    src.sendMessage(Component.text(index + ") " + type + " :: " + who));
    src.sendMessage(Component.text("   reason: " + reason));
    if (e.uuid() != null) src.sendMessage(Component.text("   uuid: " + e.uuid()));
    if (e.ip() != null) src.sendMessage(Component.text("   ip: " + e.ip()));
    src.sendMessage(Component.text("   actor: " + actor));
    src.sendMessage(Component.text("   created: " + created));
    src.sendMessage(Component.text("   expires: " + expires));
  }

  private int parsePageArg(String[] args) {
    if (args.length == 0) return 1;
    if ("detail".equalsIgnoreCase(args[0])) return 1;
    int p = parseIntSafe(args[0]);
    return p <= 0 ? 1 : p;
  }

  private int parseIntSafe(String raw) {
    try {
      return Integer.parseInt(raw);
    } catch (Exception ex) {
      return -1;
    }
  }

  private String suffix(long expiresAt) {
    if (expiresAt <= 0) return " (permanent)";
    return " (expires in " + formatDuration(secondsUntil(expiresAt)) + ")";
  }

  private String reasonSuffix(String reason) {
    if (reason == null || reason.isBlank()) return "";
    return " for: " + reason;
  }

  private String randomStealthKickMessage() {
    List<String> messages = cfg.messages.stealthBanKickMessages;
    if (messages == null || messages.isEmpty()) {
      messages = Config.Messages.defaultStealthBanKickMessages();
    }
    int idx = ThreadLocalRandom.current().nextInt(messages.size());
    String msg = messages.get(idx);
    if (msg == null || msg.isBlank()) {
      return "Disconnected";
    }
    return msg;
  }

  private static String normalize(String s) {
    if (s == null) return "";
    return s
        .replace("{player}", "<player>").replace("(player)", "<player>")
        .replace("{reason}", "<reason>").replace("(reason)", "<reason>")
        .replace("{expiry}", "<expiry>").replace("(expiry)", "<expiry>");
  }

  private record Target(UUID uuid, String name, String ip) {
    String display() {
      if (name != null && !name.isBlank()) return name;
      if (uuid != null) return uuid.toString();
      if (ip != null) return ip;
      return "unknown";
    }
  }
}
