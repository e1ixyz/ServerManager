package dev.e1ixyz.servermanager.commands;

import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

/** A menu for ChatMenu (2.5+) on the player's backend to draw. The layout matches ChatMenu's ProxyMenus. */
record ChatMenuScreen(String name, String title, List<String> body, List<Section> sections) {
  private static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from("chatmenu:menu");
  /** Backends drop the connection above 32767 bytes. */
  private static final int MAX_BYTES = 30_000;

  record Section(String header, List<String> info, List<Button> buttons) {}

  /** {@code proxy} says where the command belongs: the proxy, or the player's backend. */
  record Button(String label, String hover, boolean proxy, String command) {}

  /** False if it couldn't be sent, so the caller can fall back to chat. */
  boolean sendTo(Player player) {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (DataOutputStream out = new DataOutputStream(bytes)) {
      out.writeUTF(name);
      out.writeUTF(title);
      writeAll(out, body);
      out.writeInt(sections.size());
      for (Section section : sections) {
        out.writeUTF(section.header());
        writeAll(out, section.info());
        out.writeInt(section.buttons().size());
        for (Button button : section.buttons()) {
          out.writeUTF(button.label());
          out.writeUTF(button.hover());
          out.writeBoolean(button.proxy());
          out.writeUTF(button.command());
        }
      }
    } catch (IOException ex) {
      return false;
    }
    return bytes.size() <= MAX_BYTES
        && player.getCurrentServer().map(server -> server.sendPluginMessage(CHANNEL, bytes.toByteArray())).orElse(false);
  }

  private static void writeAll(DataOutputStream out, List<String> lines) throws IOException {
    out.writeInt(lines.size());
    for (String line : lines) out.writeUTF(line);
  }
}
