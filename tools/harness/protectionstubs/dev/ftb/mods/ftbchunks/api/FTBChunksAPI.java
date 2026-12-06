package dev.ftb.mods.ftbchunks.api;

public class FTBChunksAPI {
  public interface API { ClaimedChunkManager getManager(); }
  private static final API INSTANCE = () -> new ClaimedChunkManager() { };
  public static API api() { return INSTANCE; }
}
