package dev.e1ixyz.servermanager.moderation;

import com.google.gson.Gson;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Everything staff ever did to a player, one line of JSON each. The ban and mute lists only have what still counts. */
public final class ModerationHistory {
  /** {@code action} is ban, stealthban, ipban, mute, warn, kick, unban or unmute. {@code until} is 0 for good. */
  public record Entry(long at, String action, String uuid, String name, String reason, String by, long until) {
    public boolean about(UUID player, String playerName) {
      return uuid != null ? player != null && uuid.equals(player.toString()) : name != null && name.equalsIgnoreCase(playerName);
    }
  }

  private static final Gson GSON = new Gson();

  private final Path file;
  private final Logger log;
  private final List<Entry> entries = new ArrayList<>();

  ModerationHistory(Path file, Logger log) {
    this.file = file;
    this.log = log;
    if (!Files.exists(file)) return;
    try {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (line.isBlank()) continue;
        try {
          entries.add(GSON.fromJson(line, Entry.class));
        } catch (RuntimeException ex) {
          log.warn("Skipped a line of {} that isn't readable", file);
        }
      }
    } catch (IOException ex) {
      log.warn("Failed to read {}", file, ex);
    }
  }

  public synchronized void add(String action, UUID uuid, String name, String reason, String by, long until) {
    Entry entry = new Entry(System.currentTimeMillis(), action, uuid == null ? null : uuid.toString(), name, reason, by, until);
    entries.add(entry);
    try {
      Files.writeString(file, GSON.toJson(entry) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    } catch (IOException ex) {
      log.error("Failed to add to {}", file, ex);
    }
  }

  /** The newest first. */
  public synchronized List<Entry> all() {
    List<Entry> out = new ArrayList<>(entries);
    java.util.Collections.reverse(out);
    return out;
  }

  public List<Entry> about(UUID uuid, String name) {
    return all().stream().filter(e -> e.about(uuid, name)).toList();
  }
}
