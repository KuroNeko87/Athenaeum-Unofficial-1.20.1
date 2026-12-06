package xaero.pac.common.server.api;

import xaero.pac.common.server.claims.protection.api.IChunkProtectionAPI;

public class OpenPACServerAPI {
  private static final OpenPACServerAPI INSTANCE = new OpenPACServerAPI();
  public static OpenPACServerAPI get(net.minecraft.server.MinecraftServer server) { return INSTANCE; }
  public IChunkProtectionAPI getChunkProtection() { return new IChunkProtectionAPI() { }; }
}
