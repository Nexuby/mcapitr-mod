package tr.mcapi.mod.domain.repository;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.infrastructure.storage.JsonFileStore;
import tr.mcapi.mod.validation.InvalidServerAddressException;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Locally stored favorites ({@code favorites.json}). The list is kept in memory; every change is written in the
 * background on {@code ioExecutor}, so callers on the render thread never touch the disk.
 *
 * <p>Methods are synchronized; the list is small (at most {@link #MAX_FAVORITES}).
 */
public final class FavoritesRepository {
	public static final int SCHEMA_VERSION = 1;
	public static final int MAX_FAVORITES = 100;

	public enum AddResult { ADDED, DUPLICATE, FULL }

	private record FileDto(@SerializedName("schema_version") Integer schemaVersion, List<EntryDto> favorites) {
	}

	private record EntryDto(String address, String edition, String label, @SerializedName("added_at") String addedAt) {
	}

	private final JsonFileStore store;
	private final Executor ioExecutor;
	private final Clock clock;
	private final Consumer<String> warn;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private final List<Favorite> favorites = new ArrayList<>();

	public FavoritesRepository(JsonFileStore store, Executor ioExecutor, Clock clock, Consumer<String> warn) {
		this.store = Objects.requireNonNull(store, "store");
		this.ioExecutor = Objects.requireNonNull(ioExecutor, "ioExecutor");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.warn = Objects.requireNonNull(warn, "warn");
	}

	/** Loads the file once at startup. A corrupt or newer-schema file is moved aside and the list starts empty. */
	public synchronized void load() {
		favorites.clear();
		Optional<String> text;
		try {
			text = store.read();
		} catch (IOException e) {
			recover("could not read favorites: " + e.getMessage());
			return;
		}
		if (text.isEmpty()) {
			return;
		}
		FileDto dto;
		try {
			dto = gson.fromJson(text.get(), FileDto.class);
		} catch (JsonParseException | IllegalStateException e) {
			recover("favorites file is not valid JSON");
			return;
		}
		if (dto == null || dto.favorites() == null) {
			recover("favorites file has no list");
			return;
		}
		if (dto.schemaVersion() != null && dto.schemaVersion() > SCHEMA_VERSION) {
			recover("favorites file was written by a newer version");
			return;
		}
		for (EntryDto entry : dto.favorites()) {
			Favorite favorite = toFavorite(entry);
			if (favorite != null && favorites.size() < MAX_FAVORITES && indexOf(favorite.key()) < 0) {
				favorites.add(favorite);
			}
		}
	}

	public synchronized List<Favorite> list() {
		return List.copyOf(favorites);
	}

	public synchronized boolean contains(ServerAddress address, Edition edition) {
		return indexOf(Favorite.key(address, edition)) >= 0;
	}

	public synchronized AddResult add(ServerAddress address, Edition edition, String label) {
		String key = Favorite.key(address, edition);
		if (indexOf(key) >= 0) {
			return AddResult.DUPLICATE;
		}
		if (favorites.size() >= MAX_FAVORITES) {
			return AddResult.FULL;
		}
		favorites.add(new Favorite(address, edition, label, clock.instant()));
		saveLater();
		return AddResult.ADDED;
	}

	public synchronized boolean remove(ServerAddress address, Edition edition) {
		int index = indexOf(Favorite.key(address, edition));
		if (index < 0) {
			return false;
		}
		favorites.remove(index);
		saveLater();
		return true;
	}

	/** Moves an entry one place up ({@code delta = -1}) or down ({@code delta = 1}). */
	public synchronized boolean move(ServerAddress address, Edition edition, int delta) {
		int index = indexOf(Favorite.key(address, edition));
		int target = index + delta;
		if (index < 0 || target < 0 || target >= favorites.size()) {
			return false;
		}
		favorites.add(target, favorites.remove(index));
		saveLater();
		return true;
	}

	public synchronized void clear() {
		favorites.clear();
		saveLater();
	}

	private int indexOf(String key) {
		for (int i = 0; i < favorites.size(); i++) {
			if (favorites.get(i).key().equals(key)) {
				return i;
			}
		}
		return -1;
	}

	private void recover(String message) {
		warn.accept(message + "; " + store.quarantine().map(p -> "moved to " + p.getFileName()).orElse("starting empty"));
		favorites.clear();
	}

	private void saveLater() {
		String json = gson.toJson(toDto());
		ioExecutor.execute(() -> {
			try {
				store.write(json);
			} catch (IOException e) {
				warn.accept("could not save favorites: " + e.getMessage());
			}
		});
	}

	private FileDto toDto() {
		List<EntryDto> entries = new ArrayList<>(favorites.size());
		for (Favorite favorite : favorites) {
			entries.add(new EntryDto(favorite.address().toDisplayString(), favorite.edition().name().toLowerCase(java.util.Locale.ROOT),
					favorite.label(), favorite.addedAt().toString()));
		}
		return new FileDto(SCHEMA_VERSION, entries);
	}

	private Favorite toFavorite(EntryDto entry) {
		if (entry == null || entry.address() == null) {
			return null;
		}
		try {
			ServerAddress address = ServerAddress.parse(entry.address());
			Instant addedAt;
			try {
				addedAt = entry.addedAt() == null ? clock.instant() : Instant.parse(entry.addedAt());
			} catch (java.time.format.DateTimeParseException e) {
				addedAt = clock.instant();
			}
			return new Favorite(address, Edition.fromApi(entry.edition()), entry.label(), addedAt);
		} catch (InvalidServerAddressException | IllegalArgumentException e) {
			return null;
		}
	}
}
