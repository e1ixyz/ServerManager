package dev.e1ixyz.servermanager.commands;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Chat messages that aren't in the config. Messages are white, and dark red when something didn't work, with the
 * names and numbers in it white: "§4Failed to connect to §fsmp§4."
 */
final class Say {
  private Say() {}

  static Component of(String text) {
    return LegacyComponentSerializer.legacySection().deserialize(text);
  }
}
