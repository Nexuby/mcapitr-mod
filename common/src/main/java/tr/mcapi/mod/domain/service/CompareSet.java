package tr.mcapi.mod.domain.service;

import java.util.ArrayList;
import java.util.List;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Servers picked for the Compare tab, in the order they were added. Kept in memory only; it is empty after a
 * restart. Synchronized because screens and callbacks may touch it from different places on the client thread.
 */
public final class CompareSet {
	public static final int MAX_SERVERS = 5;
	public static final int MIN_SERVERS = 2;

	public record Entry(ServerAddress address, Edition edition, String name) {
		public String key() {
			return Favorite.key(address, edition);
		}
	}

	public enum AddResult { ADDED, DUPLICATE, FULL }

	private final List<Entry> entries = new ArrayList<>();

	public synchronized AddResult add(ServerAddress address, Edition edition, String name) {
		if (contains(address, edition)) {
			return AddResult.DUPLICATE;
		}
		if (entries.size() >= MAX_SERVERS) {
			return AddResult.FULL;
		}
		entries.add(new Entry(address, edition, name));
		return AddResult.ADDED;
	}

	public synchronized boolean remove(ServerAddress address, Edition edition) {
		String key = Favorite.key(address, edition);
		return entries.removeIf(entry -> entry.key().equals(key));
	}

	public synchronized boolean contains(ServerAddress address, Edition edition) {
		String key = Favorite.key(address, edition);
		return entries.stream().anyMatch(entry -> entry.key().equals(key));
	}

	public synchronized List<Entry> list() {
		return List.copyOf(entries);
	}

	public synchronized void clear() {
		entries.clear();
	}
}
