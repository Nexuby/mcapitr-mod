package tr.mcapi.mod.domain.repository;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;

import tr.mcapi.mod.infrastructure.storage.JsonFileStore;

/**
 * Optional local play history ({@code sessions.json}): when the player joined and left a multiplayer server and the
 * total time per server. Only the server address as typed in Minecraft and timestamps are stored; never the
 * player name, UUID or any account data, and nothing here is sent to MCAPI.TR.
 *
 * <p>Methods are synchronized; writes happen on {@code ioExecutor}.
 */
public final class SessionHistoryRepository {
	public static final int SCHEMA_VERSION = 1;
	public static final int MAX_SESSIONS = 50;
	public static final int MAX_SERVERS = 100;
	public static final int MAX_ADDRESS_LENGTH = 255;
	/** Sessions shorter than this (failed joins, instant kicks) are not recorded. */
	public static final Duration MIN_SESSION = Duration.ofSeconds(5);

	public record Session(String address, Instant start, Instant end) {
		public Duration duration() {
			return Duration.between(start, end);
		}
	}

	public record ServerTotal(String address, Duration total, Instant lastPlayed) {
	}

	private record FileDto(@SerializedName("schema_version") Integer schemaVersion, List<SessionDto> sessions,
			List<TotalDto> totals) {
	}

	private record SessionDto(String address, String start, String end) {
	}

	private record TotalDto(String address, @SerializedName("seconds") Long seconds, @SerializedName("last_played") String lastPlayed) {
	}

	private final JsonFileStore store;
	private final Executor ioExecutor;
	private final Clock clock;
	private final Consumer<String> warn;
	private final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private final List<Session> sessions = new ArrayList<>();
	private final Map<String, ServerTotal> totals = new LinkedHashMap<>();
	private String openAddress;
	private Instant openStart;

	public SessionHistoryRepository(JsonFileStore store, Executor ioExecutor, Clock clock, Consumer<String> warn) {
		this.store = Objects.requireNonNull(store, "store");
		this.ioExecutor = Objects.requireNonNull(ioExecutor, "ioExecutor");
		this.clock = Objects.requireNonNull(clock, "clock");
		this.warn = Objects.requireNonNull(warn, "warn");
	}

	public synchronized void load() {
		sessions.clear();
		totals.clear();
		Optional<String> text;
		try {
			text = store.read();
		} catch (IOException e) {
			recover("could not read session history: " + e.getMessage());
			return;
		}
		if (text.isEmpty()) {
			return;
		}
		FileDto dto;
		try {
			dto = gson.fromJson(text.get(), FileDto.class);
		} catch (JsonParseException | IllegalStateException e) {
			recover("session history is not valid JSON");
			return;
		}
		if (dto == null || (dto.schemaVersion() != null && dto.schemaVersion() > SCHEMA_VERSION)) {
			recover("session history has an unknown format");
			return;
		}
		if (dto.sessions() != null) {
			for (SessionDto entry : dto.sessions()) {
				Session session = toSession(entry);
				if (session != null && sessions.size() < MAX_SESSIONS) {
					sessions.add(session);
				}
			}
		}
		if (dto.totals() != null) {
			for (TotalDto entry : dto.totals()) {
				String address = cleanAddress(entry == null ? null : entry.address());
				Instant last = entry == null ? null : parse(entry.lastPlayed());
				if (address != null && last != null && entry.seconds() != null && entry.seconds() >= 0
						&& totals.size() < MAX_SERVERS) {
					totals.putIfAbsent(key(address), new ServerTotal(address, Duration.ofSeconds(entry.seconds()), last));
				}
			}
		}
	}

	/** Called when the player joins a multiplayer server. An unfinished earlier session is closed first. */
	public synchronized void start(String address) {
		String clean = cleanAddress(address);
		if (openAddress != null) {
			end();
		}
		if (clean != null) {
			openAddress = clean;
			openStart = clock.instant();
		}
	}

	/** Called when the player leaves. Returns the recorded session, if it was long enough to keep. */
	public synchronized Optional<Session> end() {
		if (openAddress == null) {
			return Optional.empty();
		}
		Session session = new Session(openAddress, openStart, clock.instant());
		openAddress = null;
		openStart = null;
		if (session.duration().compareTo(MIN_SESSION) < 0) {
			return Optional.empty();
		}
		sessions.add(0, session);
		while (sessions.size() > MAX_SESSIONS) {
			sessions.remove(sessions.size() - 1);
		}
		String key = key(session.address());
		ServerTotal previous = totals.remove(key);
		Duration total = previous == null ? session.duration() : previous.total().plus(session.duration());
		totals.put(key, new ServerTotal(session.address(), total, session.end()));
		while (totals.size() > MAX_SERVERS) {
			String oldest = totals.values().stream().min(Comparator.comparing(ServerTotal::lastPlayed))
					.map(t -> key(t.address())).orElseThrow();
			totals.remove(oldest);
		}
		saveLater();
		return Optional.of(session);
	}

	/** Start of the session being recorded, if any. */
	public synchronized Optional<Instant> openSince() {
		return Optional.ofNullable(openStart);
	}

	/** Most recent first. */
	public synchronized List<Session> recent() {
		return List.copyOf(sessions);
	}

	/** Longest total first. */
	public synchronized List<ServerTotal> totals() {
		return totals.values().stream().sorted(Comparator.comparing(ServerTotal::total).reversed()).toList();
	}

	/** Deletes the whole history, including the session in progress. */
	public synchronized void clear() {
		sessions.clear();
		totals.clear();
		openAddress = null;
		openStart = null;
		saveLater();
	}

	private void recover(String message) {
		warn.accept(message + "; " + store.quarantine().map(p -> "moved to " + p.getFileName()).orElse("starting empty"));
		sessions.clear();
		totals.clear();
	}

	private void saveLater() {
		List<SessionDto> sessionDtos = sessions.stream()
				.map(s -> new SessionDto(s.address(), s.start().toString(), s.end().toString())).toList();
		List<TotalDto> totalDtos = totals.values().stream()
				.map(t -> new TotalDto(t.address(), t.total().toSeconds(), t.lastPlayed().toString())).toList();
		String json = gson.toJson(new FileDto(SCHEMA_VERSION, sessionDtos, totalDtos));
		ioExecutor.execute(() -> {
			try {
				store.write(json);
			} catch (IOException e) {
				warn.accept("could not save session history: " + e.getMessage());
			}
		});
	}

	private static Session toSession(SessionDto entry) {
		if (entry == null) {
			return null;
		}
		String address = cleanAddress(entry.address());
		Instant start = parse(entry.start());
		Instant end = parse(entry.end());
		if (address == null || start == null || end == null || end.isBefore(start)) {
			return null;
		}
		return new Session(address, start, end);
	}

	private static Instant parse(String value) {
		if (value == null) {
			return null;
		}
		try {
			return Instant.parse(value);
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	static String cleanAddress(String address) {
		if (address == null) {
			return null;
		}
		String clean = address.strip();
		if (clean.isEmpty() || clean.length() > MAX_ADDRESS_LENGTH || clean.chars().anyMatch(Character::isISOControl)) {
			return null;
		}
		return clean;
	}

	private static String key(String address) {
		return address.toLowerCase(Locale.ROOT);
	}
}
