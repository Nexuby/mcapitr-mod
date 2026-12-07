package tr.mcapi.mod.fabric.integration;

import java.util.Optional;

import net.minecraft.client.multiplayer.ServerData;

/**
 * The address of the last multiplayer server the player tried to join, kept in memory only. LAN and Realms entries
 * are not kept: MCAPI.TR cannot reach them and they are not sent to it.
 */
public final class LastServer {
	private static volatile String address;

	private LastServer() {
	}

	public static void remember(ServerData data) {
		address = data == null || data.ip == null || data.isLan() || data.isRealm() ? null : data.ip.strip();
	}

	public static Optional<String> address() {
		return Optional.ofNullable(address).filter(value -> !value.isEmpty());
	}
}
