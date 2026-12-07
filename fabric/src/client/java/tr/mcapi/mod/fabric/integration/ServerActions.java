package tr.mcapi.mod.fabric.integration;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Player actions that use Minecraft's own systems: joining through vanilla's connect screen, adding to the
 * vanilla server list and copying to the clipboard. No custom protocol code is involved.
 */
public final class ServerActions {
	public enum ListResult { ADDED, ALREADY_PRESENT }

	private ServerActions() {
	}

	/** A Java client cannot join Bedrock servers, so Join and Add to list are offered only for Java (or unknown). */
	public static boolean canJoin(Edition edition) {
		return edition != Edition.BEDROCK;
	}

	private static String ipOf(ServerAddress address) {
		return address.toDisplayString();
	}

	public static void join(Screen parent, ServerAddress address) {
		Minecraft minecraft = Minecraft.getInstance();
		String ip = ipOf(address);
		ServerData data = new ServerData(address.host(), ip, ServerData.Type.OTHER);
		ConnectScreen.startConnecting(parent, minecraft, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(ip),
				data, false, null);
	}

	/**
	 * Adds the server to {@code servers.dat} unless an entry with the same address already exists. A fresh list is
	 * loaded from disk; the vanilla multiplayer screen reloads it when it is shown again.
	 */
	public static ListResult addToServerList(ServerAddress address) {
		Minecraft minecraft = Minecraft.getInstance();
		ServerList list = new ServerList(minecraft);
		list.load();
		String ip = ipOf(address);
		for (int i = 0; i < list.size(); i++) {
			ServerData existing = list.get(i);
			if (existing != null && existing.ip != null && sameAddress(existing.ip, ip)) {
				return ListResult.ALREADY_PRESENT;
			}
		}
		list.add(new ServerData(address.host(), ip, ServerData.Type.OTHER), false);
		list.save();
		return ListResult.ADDED;
	}

	private static boolean sameAddress(String a, String b) {
		String left = a.strip().toLowerCase(java.util.Locale.ROOT);
		String right = b.strip().toLowerCase(java.util.Locale.ROOT);
		return left.equals(right) || left.equals(right + ":25565") || right.equals(left + ":25565");
	}

	public static void copy(ServerAddress address) {
		Minecraft.getInstance().keyboardHandler.setClipboard(ipOf(address));
	}

	public static void toast(Component title, Component message) {
		Minecraft minecraft = Minecraft.getInstance();
		SystemToast.addOrUpdate(minecraft.gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, message);
	}
}
