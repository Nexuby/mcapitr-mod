package tr.mcapi.mod.domain.service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.domain.model.ServerSummary;

/**
 * Servers the player opened in this game session, newest first. Kept in memory only and never sent anywhere.
 * Methods are synchronized; callers are UI code.
 */
public final class RecentServers {
	public static final int MAX_ENTRIES = 8;

	private final Deque<ServerSummary> entries = new ArrayDeque<>();

	public synchronized void add(ServerSummary server) {
		Objects.requireNonNull(server, "server");
		String key = Favorite.key(server.address(), server.edition());
		entries.removeIf(existing -> Favorite.key(existing.address(), existing.edition()).equals(key));
		entries.addFirst(server);
		while (entries.size() > MAX_ENTRIES) {
			entries.removeLast();
		}
	}

	public synchronized List<ServerSummary> list() {
		return new ArrayList<>(entries);
	}

	public synchronized void clear() {
		entries.clear();
	}
}
