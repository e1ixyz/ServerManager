package dev.e1ixyz.servermanager.moderation;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** What the servers have on file about players, also the ones who aren't online: Essentials' user files and the game's statistics. */
public final class PlayerRecords {
  /** One player on one server. {@code seen} is when they last joined or left. */
  public record Visit(String server, UUID uuid, String name, long seen, String ip) {}

  private record Read(long changed, Visit visit) {}

  private static final String USERS = "plugins/Essentials/userdata";

  private final Supplier<Map<String, Path>> servers;
  private final Map<Path, Read> files = new ConcurrentHashMap<>();

  public PlayerRecords(Supplier<Map<String, Path>> servers) { this.servers = servers; }

  /** Everyone on every server. Only files that changed since the last time are read again. */
  public List<Visit> all() {
    List<Visit> out = new ArrayList<>();
    servers.get().forEach((server, folder) -> {
      Path users = folder.resolve(USERS);
      if (!Files.isDirectory(users)) return;
      try (DirectoryStream<Path> found = Files.newDirectoryStream(users, "*.yml")) {
        for (Path file : found) {
          Visit visit = read(server, file);
          if (visit != null) out.add(visit);
        }
      } catch (IOException ex) {
        // a server that's being moved or restored; the others still count
      }
    });
    return out;
  }

  /** This player's visits, the latest first. */
  public List<Visit> of(UUID uuid) {
    return all().stream().filter(v -> v.uuid().equals(uuid)).sorted(Comparator.comparingLong(Visit::seen).reversed()).toList();
  }

  /** Who has this name now, going by their last visit anywhere. */
  public Visit byName(String name) {
    return all().stream().filter(v -> v.name().equalsIgnoreCase(name)).max(Comparator.comparingLong(Visit::seen)).orElse(null);
  }

  /** Players whose name has this in it, each once, the ones that start with it first. */
  public List<Visit> search(String part) {
    String wanted = part.toLowerCase(Locale.ROOT);
    Map<UUID, Visit> latest = new java.util.HashMap<>();
    for (Visit v : all()) latest.merge(v.uuid(), v, (a, b) -> a.seen() >= b.seen() ? a : b);
    return latest.values().stream().filter(v -> v.name().toLowerCase(Locale.ROOT).contains(wanted))
        .sorted(Comparator.comparing((Visit v) -> !v.name().toLowerCase(Locale.ROOT).startsWith(wanted)).thenComparing(Visit::name, String.CASE_INSENSITIVE_ORDER)).toList();
  }

  /** Names of other players who joined from one of this player's last addresses. */
  public List<String> sameConnection(UUID uuid) {
    List<Visit> all = all();
    List<String> ips = all.stream().filter(v -> v.uuid().equals(uuid) && !v.ip().isEmpty()).map(Visit::ip).distinct().toList();
    return all.stream().filter(v -> !v.uuid().equals(uuid) && ips.contains(v.ip())).map(Visit::name).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
  }

  /** Hours played there, or -1 if the game has no statistics about them. */
  public long hours(String server, UUID uuid) {
    Path folder = servers.get().get(server);
    if (folder == null) return -1;
    for (String place : List.of("world/players/stats/", "world/stats/")) { // the first since Minecraft 26
      Path file = folder.resolve(place + uuid + ".json");
      if (!Files.isRegularFile(file)) continue;
      try {
        JsonObject custom = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("stats").getAsJsonObject("minecraft:custom");
        return custom.get("minecraft:play_time").getAsLong() / (20 * 60 * 60);
      } catch (IOException | RuntimeException ex) {
        return -1;
      }
    }
    return -1;
  }

  private Visit read(String server, Path file) {
    try {
      long changed = Files.getLastModifiedTime(file).toMillis();
      Read known = files.get(file);
      if (known != null && known.changed() == changed) return known.visit();
      String id = file.getFileName().toString().replace(".yml", ""), name = "", ip = "";
      long seen = 0;
      // These four are all that's needed, and the files can have hundreds of homes and mails in them.
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (line.startsWith("last-account-name: ")) name = value(line);
        else if (line.startsWith("ip-address: ")) ip = value(line);
        else if (line.startsWith("  login: ") || line.startsWith("  logout: ")) seen = Math.max(seen, Long.parseLong(value(line)));
      }
      Visit visit = name.isEmpty() ? null : new Visit(server, UUID.fromString(id), name, seen, ip);
      files.put(file, new Read(changed, visit));
      return visit;
    } catch (IOException | IllegalArgumentException ex) {
      return null; // being written right now, or not a player's file
    }
  }

  private static String value(String line) {
    String v = line.substring(line.indexOf(':') + 1).strip();
    return v.length() > 1 && (v.startsWith("'") || v.startsWith("\"")) ? v.substring(1, v.length() - 1) : v;
  }
}
