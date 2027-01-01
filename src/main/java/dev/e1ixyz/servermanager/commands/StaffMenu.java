package dev.e1ixyz.servermanager.commands;

import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import dev.e1ixyz.servermanager.ServerManagerPlugin;
import dev.e1ixyz.servermanager.Vanished;
import dev.e1ixyz.servermanager.moderation.ModerationHistory;
import dev.e1ixyz.servermanager.moderation.ModerationService;
import dev.e1ixyz.servermanager.moderation.PlayerRecords;
import dev.e1ixyz.servermanager.whitelist.WhitelistService;
import io.github.e1ixyz.chatmenu.proxy.ProxyScreen;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * /staff: one menu for everything staff do. A page per player leads to punishing them, their record, reports about them,
 * their things and where they've been. ChatMenu draws it.
 *
 * Every page is a command of its own. Punishing is ChatMenu's own /punish menu, and whatever happens on a server is that
 * server's command, so the menu allows nothing that typing doesn't. Buttons for commands somebody may not use are left out.
 */
public final class StaffMenu implements SimpleCommand {
  private static final Pattern NAME = Pattern.compile("\\.?\\w{1,16}");
  private static final String[] ANY = {"reportsystem.reports", "servermanager.moderation.view", "servermanager.moderation.ban", "servermanager.moderation.mute",
      "servermanager.moderation.warn", "servermanager.moderation.kick"};
  private static final int MOST = 200, LINES = 7;

  private record Known(UUID uuid, String name, Player online) {}

  private final ServerManagerPlugin plugin;
  private final ProxyServer proxy;
  private final ModerationCommands commands;
  private final PlayerRecords records;
  private volatile ModerationService moderation;
  private volatile WhitelistService whitelist;

  public StaffMenu(ServerManagerPlugin plugin, ProxyServer proxy, ModerationCommands commands) {
    this.plugin = plugin;
    this.proxy = proxy;
    this.commands = commands;
    this.records = new PlayerRecords(plugin::resolveManagedServerWorkingDirectories);
  }

  /** ChatMenu is a separate plugin, and one from before 2.11 can't draw these. */
  public static boolean supported() {
    try {
      Class.forName("io.github.e1ixyz.chatmenu.proxy.ProxyScreen");
      return true;
    } catch (ClassNotFoundException ex) {
      return false;
    }
  }

  public void updateState(ModerationService moderation, WhitelistService whitelist) {
    this.moderation = moderation;
    this.whitelist = whitelist;
  }

  @Override
  public boolean hasPermission(Invocation invocation) {
    return !(invocation.source() instanceof Player) || ModerationCommands.has(invocation.source(), ANY);
  }

  @Override
  public void execute(Invocation invocation) {
    if (!(invocation.source() instanceof Player viewer)) {
      invocation.source().sendMessage(Component.text("Players only. In the console, use /banlist, /mutelist and /reports."));
      return;
    }
    if (!open(viewer, invocation.arguments())) viewer.sendMessage(Component.text("The staff menu couldn't be shown on this server.", NamedTextColor.RED));
  }

  boolean open(Player viewer, String... args) {
    String what = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT), arg = args.length > 1 ? args[1] : "", more = args.length > 2 ? args[2] : "";
    boolean lists = views(viewer);
    return (switch (what) {
      case "" -> home(viewer, null);
      case "players" -> players(viewer);
      case "find" -> arg.isEmpty() ? find(null, "") : found(viewer, arg);
      case "player" -> player(viewer, arg, null);
      case "about" -> about(viewer, arg);
      case "record" -> record(viewer, arg, number(more), null);
      case "bans", "mutes" -> lists ? active(what.equals("mutes"), null) : home(viewer, null);
      case "entry" -> lists ? entry(viewer, arg) : home(viewer, null);
      case "lift" -> lift(viewer, arg, more);
      case "log" -> lists ? log(number(arg)) : home(viewer, null);
      case "tools" -> tools(viewer);
      default -> player(viewer, args[0], null);
    }).show(viewer);
  }

  private static boolean views(Player viewer) { return ModerationCommands.has(viewer, "servermanager.moderation.view", "servermanager.moderation.ban"); }

  /* ------------------------------ first page ------------------------------ */

  private ProxyScreen home(Player viewer, Component notice) {
    int online = Vanished.seenBy(proxy, viewer, proxy.getAllPlayers()).size(), reports = reports(null);
    ProxyScreen s = new ProxyScreen("staff", "Staff", "staff").picture("punish").notice(notice)
        .under(reports > 0 ? "&e" + reports + (reports == 1 ? " report is" : " reports are") + " waiting" : "&7No reports are waiting");
    s.button("Players").icon("people").value("&7" + online).hover("&7Everyone who's online").opens("staff players");
    s.button("Find Someone").icon("eye").hover("&7Also players who aren't online").opens("staff find");
    if (reports >= 0 && viewer.hasPermission("reportsystem.reports")) s.button("Reports").icon("list").value((reports > 0 ? "&e" : "&7") + reports).opens("reports");
    if (views(viewer)) {
      s.button("Bans").icon("gavel").value("&7" + moderation.bans().size()).opens("staff bans");
      s.button("Mutes").icon("mute").value("&7" + moderation.mutes().size()).opens("staff mutes");
      s.button("History").icon("scroll").hover("&7What staff did lately").opens("staff log");
    }
    s.button("My Tools").icon("gear").hover("&7Vanish, fly, inspect blocks and more").opens("staff tools");
    return s;
  }

  private ProxyScreen players(Player viewer) {
    List<Player> all = Vanished.seenBy(proxy, viewer, proxy.getAllPlayers()).stream().sorted(Comparator.comparing(Player::getUsername, String.CASE_INSENSITIVE_ORDER)).limit(MOST).toList();
    ProxyScreen s = new ProxyScreen("staff-players", "Online", "staff players").picture("punish").under("&7Pick someone");
    for (Player p : all) {
      String server = server(viewer, p);
      ProxyScreen.Button b = s.button(p.getUsername()).face(p.getUsername(), p).opens("staff player " + p.getUsername());
      if (server != null) b.value("&7" + server);
      if (Vanished.is(proxy, p)) b.hover("&7Vanished. Players think they're offline");
    }
    return s;
  }

  private ProxyScreen find(Component notice, String typed) {
    ProxyScreen s = new ProxyScreen("staff-find", "Find Someone", "staff find").picture("punish").notice(notice).under("&7Part of the name is enough").input("Name", typed, 16);
    s.button("Search").icon("eye").opens("staff find %typed%");
    return s;
  }

  private ProxyScreen found(Player viewer, String part) {
    List<PlayerRecords.Visit> hits = records.search(part);
    if (hits.isEmpty()) return known(viewer, part) != null ? player(viewer, part, null) : find(bad("Nobody with \"" + part + "\" in their name has played here."), part.length() > 16 ? "" : part);
    if (hits.size() == 1) return player(viewer, hits.get(0).name(), null);
    ProxyScreen s = new ProxyScreen("staff-found", "Found " + hits.size(), "staff find " + part).picture("punish").under("&7Names with \"" + part.replace("&", "") + "\"");
    for (PlayerRecords.Visit v : hits.subList(0, Math.min(MOST, hits.size()))) {
      Player online = proxy.getPlayer(v.uuid()).filter(p -> Vanished.seenBy(proxy, viewer, p)).orElse(null);
      s.button(v.name()).face(v.name(), online).value(online != null ? "&aonline" : "&7" + since(v.seen())).opens("staff player " + v.name());
    }
    return s;
  }

  /* ------------------------------ one player ------------------------------ */

  private Known known(Player viewer, String name) {
    if (!NAME.matcher(name).matches()) return null;
    Player online = proxy.getPlayer(name).filter(p -> Vanished.seenBy(proxy, viewer, p)).orElse(null);
    if (online != null) return new Known(online.getUniqueId(), online.getUsername(), online);
    PlayerRecords.Visit visit = records.byName(name);
    if (visit != null) return new Known(visit.uuid(), visit.name(), null);
    var listed = whitelist == null ? java.util.Optional.<WhitelistService.Entry>empty() : whitelist.lookup(null, name);
    if (listed.isPresent()) return new Known(listed.get().uuid(), listed.get().lastKnownName(), null);
    ModerationService.Entry entry = moderation.findBanByName(name) != null ? moderation.findBanByName(name) : moderation.findMuteByName(name);
    return entry == null || entry.uuid() == null ? null : new Known(entry.uuid(), entry.name(), null);
  }

  private ProxyScreen player(Player viewer, String typed, Component notice) {
    Known who = known(viewer, typed);
    if (who == null) return find(bad("Nobody called \"" + typed + "\" has played here."), typed.length() > 16 ? "" : typed);
    String name = who.name();
    Player p = who.online();
    ProxyScreen s = new ProxyScreen("staff-player", name, "staff player " + name).picture("punish").person(name, p).notice(notice);
    List<PlayerRecords.Visit> visits = visits(viewer, who.uuid());
    String here = viewer.getCurrentServer().map(c -> c.getServerInfo().getName()).orElse(""), there = p == null ? null : server(viewer, p);
    s.under(p != null ? "&aOnline" + (there == null ? "" : " on " + there) + (Vanished.is(proxy, p) ? "&7, vanished" : "") : visits.isEmpty() ? "&7Not seen on any server" : "&7Last on " + visits.get(0).server() + ", " + ago(visits.get(0).seen()));
    ModerationService.Entry ban = ban(who, visits), mute = moderation.findMute(who.uuid());
    if (ban != null) s.under(Component.text(ban.uuid() == null ? "Their connection is banned" : "Banned " + left(ban.expiresAt()), NamedTextColor.RED));
    else if (mute != null) s.under(Component.text("Muted " + left(mute.expiresAt()), NamedTextColor.GOLD));

    s.button("Punish").icon("gavel").color(NamedTextColor.RED).hover("&7Warn, kick, mute or ban").opensHere("punish " + name, "chatmenu.punish");
    if (views(viewer)) {
      int before = moderation.history().about(who.uuid(), name).size();
      s.button("Record").icon("scroll").value(ban != null ? "&cbanned" : mute != null ? "&6muted" : before == 0 ? "&7clean" : "&7" + before).hover("&7Bans, mutes, kicks and warnings").opens("staff record " + name);
    }
    int reports = reports(name);
    if (reports >= 0 && viewer.hasPermission("reportsystem.reports")) s.button("Reports").icon("list").value((reports > 0 ? "&e" : "&7") + reports).hover("&7What others reported about them").opens("reports about " + name);
    s.button("Details").icon("book").hover("&7Where and how much they've played").opens("staff about " + name);
    boolean self = viewer.equals(p);
    if (p != null && !self) {
      s.button("Go to Them").icon("pearl").here("tp " + name, "essentials.tp");
      s.button("Bring Them").icon("boot").here("tphere " + name, "essentials.tphere");
      if (proxy.getCommandManager().hasCommand("players")) s.button("Message").icon("mail").opens("players write " + name);
    }
    if (p != null && here.equals(there)) {
      s.button("Inventory").icon("chest").here("invsee " + name, "essentials.invsee");
      s.button("Ender Chest").icon("chest").here("enderchest " + name, "essentials.enderchest.others");
    } else if (there != null) {
      s.button("Inventory").icon("chest").value("&7" + there).hover("&7Go to " + there + " to look inside");
    }
    s.button("Lost Items").icon("undo").hover("&7Saved inventories from this server, to give back").here("irp restore " + name, "inventoryrollbackplus.viewbackups");
    s.button("Block Log").icon("pick").hover("&7What they built and broke on this server").hover("&7in the last 3 days. It comes in chat").here("co lookup u:" + name + " t:3d", "coreprotect.lookup");
    return s;
  }

  private ProxyScreen about(Player viewer, String typed) {
    Known who = known(viewer, typed);
    if (who == null) return player(viewer, typed, null);
    ProxyScreen s = new ProxyScreen("staff-about", "About " + who.name(), "staff about " + who.name()).picture("punish");
    List<PlayerRecords.Visit> visits = visits(viewer, who.uuid());
    String now = who.online() == null ? "" : who.online().getCurrentServer().map(c -> c.getServerInfo().getName()).orElse("");
    for (PlayerRecords.Visit v : visits) {
      long hours = records.hours(v.server(), v.uuid());
      s.text("&b" + v.server() + "&7: " + (v.server().equals(now) ? "&ahere now" : "last on " + ago(v.seen())) + (hours < 0 ? "" : "&7, " + (hours == 0 ? "less than an hour" : hours + (hours == 1 ? " hour" : " hours")) + " played"));
    }
    if (visits.isEmpty()) s.text("&7No server has anything on them.");
    if (ModerationCommands.has(viewer, "servermanager.moderation.ipban", "servermanager.moderation.ban")) {
      List<String> same = records.sameConnection(who.uuid());
      s.text("&7Same connection as: &f" + (same.isEmpty() ? "nobody else" : String.join(", ", same.subList(0, Math.min(8, same.size())))));
    }
    s.text("&8" + who.uuid());
    return s;
  }

  private ProxyScreen record(Player viewer, String typed, int page, Component notice) {
    Known who = known(viewer, typed);
    if (who == null || !views(viewer)) return player(viewer, typed, null);
    String name = who.name();
    ProxyScreen s = new ProxyScreen("staff-record", name + "'s Record", "staff record " + name).picture("punish").notice(notice);
    ModerationService.Entry ban = ban(who, visits(viewer, who.uuid())), mute = moderation.findMute(who.uuid());
    if (ban != null) s.under(Component.text((ban.uuid() == null ? "Their connection is banned " : "Banned ") + left(ban.expiresAt()), NamedTextColor.RED));
    if (mute != null) s.under(Component.text("Muted " + left(mute.expiresAt()), NamedTextColor.GOLD));
    if (ban == null && mute == null) s.under("&7Nothing counts right now");
    List<ModerationHistory.Entry> all = moderation.history().about(who.uuid(), name);
    // From before the history was kept.
    for (ModerationService.Entry e : new ModerationService.Entry[]{ban, mute}) {
      if (e != null && all.stream().noneMatch(h -> Math.abs(h.at() - e.createdAt()) < 5000)) s.text(sentence(e.type() == ModerationService.Type.MUTE ? "mute" : e.uuid() == null ? "ipban" : "ban", null, e.actor(), e.createdAt(), e.expiresAt(), e.reason()));
    }
    lines(s, all, page, "staff record " + name, false);
    if (all.isEmpty() && ban == null && mute == null) s.text("&7No bans, mutes, kicks or warnings since this list was started on December 31, 2026.");
    if (ban != null && ModerationCommands.has(viewer, "servermanager.moderation.unban")) s.button("Unban").icon("undo").opens("staff lift " + key(ban) + " " + name);
    if (mute != null && ModerationCommands.has(viewer, "servermanager.moderation.unmute")) s.button("Unmute").icon("undo").opens("staff lift mute:" + mute.uuid() + " " + name);
    s.button("Punish").icon("gavel").color(NamedTextColor.RED).opensHere("punish " + name, "chatmenu.punish");
    return s;
  }

  /* ------------------------------ lists ------------------------------ */

  private ProxyScreen active(boolean mutes, Component notice) {
    List<ModerationService.Entry> all = mutes ? moderation.mutes() : moderation.bans();
    ProxyScreen s = new ProxyScreen(mutes ? "staff-mutes" : "staff-bans", mutes ? "Mutes" : "Bans", mutes ? "staff mutes" : "staff bans").picture("punish").columns(1).notice(notice)
        .under(all.isEmpty() ? "&7Nobody is " + (mutes ? "muted" : "banned") : "&7The latest comes first");
    for (ModerationService.Entry e : all.subList(0, Math.min(MOST, all.size()))) {
      String name = commands.displayName(e);
      ProxyScreen.Button b = s.button(name).value(e.expiresAt() == 0 ? "&cfor good" : "&e" + span(e.expiresAt() - System.currentTimeMillis()) + " left")
          .hover(Component.text(reason(e.reason()), NamedTextColor.YELLOW)).hover("&7By " + e.actor() + ", " + ago(e.createdAt())).opens("staff entry " + key(e));
      if (e.uuid() == null) b.icon("net");
      else b.face(name, null);
    }
    return s;
  }

  /** How a ban or mute is named in commands: mute:uuid, ban:uuid or ip:address. */
  private static String key(ModerationService.Entry e) {
    return e.type() == ModerationService.Type.MUTE ? "mute:" + e.uuid() : e.uuid() == null ? "ip:" + e.ip() : "ban:" + e.uuid();
  }

  private ModerationService.Entry byKey(String key) {
    return (key.startsWith("mute:") ? moderation.mutes() : moderation.bans()).stream().filter(e -> key(e).equals(key)).findFirst().orElse(null);
  }

  private ProxyScreen entry(Player viewer, String key) {
    boolean mute = key.startsWith("mute:");
    ModerationService.Entry e = byKey(key);
    if (e == null) return active(mute, bad("That one has ended."));
    String name = commands.displayName(e);
    ProxyScreen s = new ProxyScreen("staff-entry", name, "staff entry " + key).picture("punish")
        .under(Component.text((mute ? "Muted " : e.uuid() == null ? "Connection banned " : e.type() == ModerationService.Type.STEALTH_BAN ? "Quietly banned " : "Banned ") + left(e.expiresAt()), mute ? NamedTextColor.GOLD : NamedTextColor.RED))
        .text("&7By " + e.actor() + ", " + ago(e.createdAt()) + ":").text(Component.text(reason(e.reason()), NamedTextColor.YELLOW));
    if (ModerationCommands.has(viewer, mute ? "servermanager.moderation.unmute" : "servermanager.moderation.unban")) s.button(mute ? "Unmute" : "Unban").icon("undo").opens("staff lift " + key);
    if (e.uuid() != null && NAME.matcher(name).matches()) s.button("Player Page").icon("person").opens("staff player " + name);
    return s;
  }

  /** From the lists, or from a player's record when their name comes with it. */
  private ProxyScreen lift(Player viewer, String key, String from) {
    boolean mute = key.startsWith("mute:");
    ModerationService.Entry e = byKey(key);
    boolean done = e != null && commands.lift(viewer, e);
    Component news = done ? good((mute ? "Unmuted " : "Unbanned ") + commands.displayName(e) + ".") : bad(e == null ? "That one has ended already." : "You can't do that.");
    return !from.isEmpty() ? record(viewer, from, 0, news) : views(viewer) ? active(mute, news) : home(viewer, news);
  }

  private ProxyScreen log(int page) {
    List<ModerationHistory.Entry> all = moderation.history().all();
    ProxyScreen s = new ProxyScreen("staff-log", "History", "staff log").picture("punish").under(all.isEmpty() ? "&7Nothing yet" : "&7The latest comes first");
    lines(s, all, page, "staff log", true);
    return s;
  }

  private static void lines(ProxyScreen s, List<ModerationHistory.Entry> all, int page, String command, boolean names) {
    int pages = Math.max(1, (all.size() + LINES - 1) / LINES), at = Math.max(1, Math.min(page, pages));
    for (ModerationHistory.Entry e : all.subList((at - 1) * LINES, Math.min(all.size(), at * LINES))) {
      s.text(sentence(e.action(), names ? e.name() : null, e.by(), e.at(), e.until(), e.reason()));
    }
    if (at < pages) s.button("Older").icon("scroll").opens(command + " " + (at + 1));
    if (at > 1) s.button("Newer").icon("scroll").opens(command + " " + (at - 1));
  }

  /** "2 days ago: ELX banned Steve for 7d: griefing" */
  private static Component sentence(String action, String name, String by, long at, long until, String reason) {
    String did = switch (action) {
      case "ban" -> "banned";
      case "stealthban" -> "quietly banned";
      case "ipban" -> "banned the connection of";
      case "mute" -> "muted";
      case "warn" -> "warned";
      case "kick" -> "kicked";
      case "unban" -> "unbanned";
      default -> "unmuted";
    };
    TextColor color = action.startsWith("un") ? NamedTextColor.GREEN : action.endsWith("ban") ? NamedTextColor.RED : NamedTextColor.GOLD;
    return Component.text(ago(at) + ": ", NamedTextColor.GRAY).append(Component.text(by + " " + did + " " + (name == null ? "them" : name) + (until > 0 ? " for " + span(until - at) : ""), color))
        .append(Component.text(reason == null || reason.isBlank() ? "" : ": " + reason, NamedTextColor.WHITE));
  }

  private ProxyScreen tools(Player viewer) {
    ProxyScreen s = new ProxyScreen("staff-tools", "My Tools", "staff tools").picture("punish").under("&7For the server you're on");
    s.button("Vanish").icon("eye").value(Vanished.is(proxy, viewer) ? "&aon" : "&7off").hover("&7Hides you from other players on every server,").hover("&7until you turn it off").here("vanish", "essentials.vanish");
    s.button("Fly").icon("arrow").hover("&7Turns flying on or off").here("fly", "essentials.fly");
    s.button("Spectator").icon("glow").here("gamemode spectator", "essentials.gamemode");
    s.button("Survival").icon("heart").here("gamemode survival", "essentials.gamemode");
    s.button("Inspect Blocks").icon("pick").hover("&7Then click a block to see who changed it.").hover("&7Pick this again to stop").here("co inspect", "coreprotect.inspect");
    s.button("Stash Log").icon("chest").hover("&7What went in and out of the network stash").here("stashlog", "serverbridge.stashlog");
    s.button("Make It Day").icon("clock").here("time set day", "essentials.time.set");
    s.button("Clear Sky").icon("flag").here("weather sun", "essentials.weather");
    return s;
  }

  /* ------------------------------ small things ------------------------------ */

  /** Open reports, or all reports about one player. ReportSystem is another plugin: -1 when it isn't here. */
  private int reports(String about) {
    Object other = proxy.getPluginManager().getPlugin("reportsystem").flatMap(c -> c.getInstance()).orElse(null);
    if (other == null) return -1;
    try {
      return (int) (about == null ? other.getClass().getMethod("openReports").invoke(other) : other.getClass().getMethod("reportsAbout", String.class).invoke(other, about));
    } catch (ReflectiveOperationException ex) {
      return -1;
    }
  }

  /** Their own ban, or one on the address they last used. */
  private ModerationService.Entry ban(Known who, List<PlayerRecords.Visit> visits) {
    return moderation.findBan(who.uuid(), visits.isEmpty() || visits.get(0).ip().isEmpty() ? null : visits.get(0).ip());
  }

  private List<PlayerRecords.Visit> visits(Player viewer, UUID uuid) { return records.of(uuid).stream().filter(v -> plugin.canSee(viewer, v.server())).toList(); }

  private String server(Player viewer, Player of) {
    return of.getCurrentServer().map(c -> c.getServerInfo().getName()).filter(name -> plugin.canSee(viewer, name)).orElse(null);
  }

  private static int number(String text) {
    try {
      return Integer.parseInt(text);
    } catch (NumberFormatException ex) {
      return 0;
    }
  }

  private static String reason(String reason) { return reason == null || reason.isBlank() ? "No reason given" : reason; }

  private static String left(long until) { return until <= 0 ? "for good" : "for " + span(until - System.currentTimeMillis()) + " more"; }

  private static String since(long time) { return time <= 0 ? "" : span(System.currentTimeMillis() - time); }

  private static String span(long millis) {
    long minutes = Math.max(0, millis + 59_999) / 60_000;
    return minutes < 60 ? minutes + "m" : minutes < 48 * 60 && minutes % (24 * 60) != 0 ? (minutes + 30) / 60 + "h" : (minutes + 720) / (24 * 60) + "d";
  }

  private static String ago(long time) {
    if (time <= 0) return "a while ago";
    long minutes = Math.max(0, System.currentTimeMillis() - time) / 60_000;
    if (minutes < 1) return "just now";
    long count = minutes < 60 ? minutes : minutes < 48 * 60 ? minutes / 60 : minutes / (24 * 60);
    return count + (minutes < 60 ? " minute" : minutes < 48 * 60 ? " hour" : " day") + (count == 1 ? "" : "s") + " ago";
  }

  private static Component good(String text) { return Component.text(text, NamedTextColor.GREEN); }

  private static Component bad(String text) { return Component.text(text, NamedTextColor.RED); }

  @Override
  public List<String> suggest(Invocation invocation) {
    String[] args = invocation.arguments();
    if (args.length > 1) return List.of();
    String start = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
    List<String> out = new ArrayList<>(List.of("bans", "find", "log", "mutes", "players", "tools"));
    Vanished.seenBy(proxy, invocation.source(), proxy.getAllPlayers()).forEach(p -> out.add(p.getUsername()));
    return out.stream().filter(x -> x.toLowerCase(Locale.ROOT).startsWith(start)).toList();
  }
}
