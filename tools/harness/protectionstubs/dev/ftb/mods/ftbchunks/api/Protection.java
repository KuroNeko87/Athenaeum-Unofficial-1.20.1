package dev.ftb.mods.ftbchunks.api;

public interface Protection {
  Protection EDIT_BLOCK = new Protection() { public String toString() { return "EDIT_BLOCK"; } };
  Protection INTERACT_BLOCK = new Protection() { public String toString() { return "INTERACT_BLOCK"; } };
}
