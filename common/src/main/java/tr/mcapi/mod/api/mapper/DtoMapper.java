package tr.mcapi.mod.api.mapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import tr.mcapi.mod.api.client.McapiApiClient;
import tr.mcapi.mod.api.dto.HistoryDataDto;
import tr.mcapi.mod.api.dto.HistoryPointDto;
import tr.mcapi.mod.api.dto.HistoryResponseDto;
import tr.mcapi.mod.api.dto.HistorySummaryDto;
import tr.mcapi.mod.api.dto.MotdDto;
import tr.mcapi.mod.api.dto.SavedServerDto;
import tr.mcapi.mod.api.dto.SavedServersMetaDto;
import tr.mcapi.mod.api.dto.SavedServersResponseDto;
import tr.mcapi.mod.api.dto.ServerStatusDto;
import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.DiscoverPage;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.domain.model.HistoryPoint;
import tr.mcapi.mod.domain.model.HistorySummary;
import tr.mcapi.mod.domain.model.ServerHistory;
import tr.mcapi.mod.domain.model.ServerStatus;
import tr.mcapi.mod.domain.model.ServerSummary;
import tr.mcapi.mod.validation.InvalidServerAddressException;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Converts API DTOs into domain models. Missing optional fields stay {@code null}; missing required structure
 * fails with {@link McapiApiException.Kind#MALFORMED_RESPONSE}. Server-written text is cleaned of control and
 * formatting characters and length-limited.
 */
public final class DtoMapper {
	public static final int MAX_MOTD_LINES = 4;
	public static final int MAX_TEXT_LENGTH = 200;

	private DtoMapper() {
	}

	public static DiscoverPage toDiscoverPage(SavedServersResponseDto dto, int requestedPage) {
		if (dto.data() == null) {
			throw malformed("servers response has no data array");
		}
		List<ServerSummary> servers = new ArrayList<>(dto.data().size());
		int skipped = 0;
		for (SavedServerDto item : dto.data()) {
			ServerSummary summary = item == null ? null : toServerSummary(item);
			if (summary == null) {
				skipped++;
			} else {
				servers.add(summary);
			}
		}
		SavedServersMetaDto meta = dto.meta();
		int page = meta != null && meta.page() != null && meta.page() >= 1 ? meta.page() : requestedPage;
		Integer nextPage = meta != null && meta.nextPage() != null && meta.nextPage() > page ? meta.nextPage() : null;
		boolean hasNext = nextPage != null && !Boolean.FALSE.equals(meta.hasNext());
		Instant asOf = meta == null ? null : parseInstant(meta.asOf());
		return new DiscoverPage(servers, page, nextPage, hasNext, asOf, skipped);
	}

	/** Returns {@code null} when the entry has no usable public address. */
	static ServerSummary toServerSummary(SavedServerDto dto) {
		Edition edition = Edition.fromApi(dto.edition());
		ServerAddress address;
		try {
			if (dto.hostname() != null && !dto.hostname().isBlank()) {
				int port = dto.port() != null ? dto.port() : edition.defaultPort();
				address = ServerAddress.of(dto.hostname(), port);
			} else if (dto.address() != null) {
				address = ServerAddress.parse(dto.address());
			} else {
				return null;
			}
		} catch (InvalidServerAddressException | IllegalArgumentException e) {
			return null;
		}
		return new ServerSummary(
				dto.serverId(),
				address,
				edition,
				availabilityFromStatusText(dto.status()),
				nonNegative(dto.playersOnline()),
				nonNegative(dto.playersMax()),
				cleanText(dto.version()),
				nonNegative(dto.ping()),
				parseInstant(dto.checkedAt()),
				parseInstant(dto.observedAt()));
	}

	public static ServerStatus toServerStatus(McapiApiClient.StatusResponse response) {
		ServerStatusDto dto = response.body();
		Availability availability;
		if (response.httpStatus() == 404) {
			availability = Availability.OFFLINE;
		} else if (Boolean.TRUE.equals(dto.online())) {
			availability = Boolean.TRUE.equals(dto.stale()) ? Availability.STALE : Availability.ONLINE;
		} else if (Boolean.FALSE.equals(dto.online())) {
			availability = Availability.OFFLINE;
		} else {
			availability = Availability.UNKNOWN;
		}
		boolean hasLiveFields = availability == Availability.ONLINE || availability == Availability.STALE;
		return new ServerStatus(
				availability,
				hasLiveFields && dto.players() != null ? nonNegative(dto.players().online()) : null,
				hasLiveFields && dto.players() != null ? nonNegative(dto.players().max()) : null,
				hasLiveFields && dto.version() != null ? cleanText(dto.version().name()) : null,
				hasLiveFields && dto.version() != null ? dto.version().protocol() : null,
				hasLiveFields ? motdLines(dto.motd()) : List.of(),
				hasLiveFields && dto.roundTripLatency() != null && dto.roundTripLatency() >= 0 ? dto.roundTripLatency() : null,
				hasLiveFields ? cleanText(dto.latencySource()) : null,
				cleanText(dto.reasonCode()),
				parseInstant(dto.observedAt()),
				parseInstant(dto.lastAttemptAt()));
	}

	public static ServerHistory toServerHistory(HistoryResponseDto dto, HistoryPeriod period) {
		HistoryDataDto data = dto.data();
		if (data == null) {
			throw malformed("history response has no data");
		}
		Instant from = parseInstant(data.from());
		Instant to = parseInstant(data.to());
		if (from == null || to == null || to.isBefore(from)) {
			throw malformed("history response has an invalid time range");
		}
		if (data.bucketSeconds() == null || data.bucketSeconds() <= 0) {
			throw malformed("history response has an invalid bucket size");
		}
		HistorySummaryDto s = data.summary();
		HistorySummary summary = s == null
				? new HistorySummary(0, 0, 0, null, null, 0, 0, null)
				: new HistorySummary(
						intOrZero(s.samples()), intOrZero(s.onlineSamples()), intOrZero(s.offlineSamples()),
						percentage(s.observedOnlinePercentage()), nonNegative(s.peakPlayers()),
						intOrZero(s.coveredBuckets()), intOrZero(s.totalBuckets()), percentage(s.coveragePercentage()));
		List<HistoryPoint> points = new ArrayList<>();
		if (data.points() != null) {
			for (HistoryPointDto p : data.points()) {
				if (p == null) {
					continue;
				}
				Instant timestamp = parseInstant(p.timestamp());
				if (timestamp == null) {
					continue;
				}
				points.add(new HistoryPoint(timestamp, intOrZero(p.samples()), intOrZero(p.onlineSamples()),
						intOrZero(p.offlineSamples()), nonNegative(p.averagePlayers()), nonNegative(p.minPlayers()),
						nonNegative(p.maxPlayers()), nonNegative(p.averagePing())));
			}
		}
		return new ServerHistory(period, from, to, data.bucketSeconds(), summary, points, cleanText(data.measurement()));
	}

	static Availability availabilityFromStatusText(String status) {
		if (status == null) {
			return Availability.UNKNOWN;
		}
		return switch (status.toLowerCase(Locale.ROOT)) {
			case "online" -> Availability.ONLINE;
			case "stale" -> Availability.STALE;
			case "offline" -> Availability.OFFLINE;
			default -> Availability.UNKNOWN;
		};
	}

	static List<String> motdLines(MotdDto motd) {
		if (motd == null) {
			return List.of();
		}
		List<String> source = motd.cleanLines();
		if (source == null || source.isEmpty()) {
			source = motd.clean() == null ? List.of() : List.of(motd.clean().split("\n", -1));
		}
		List<String> lines = new ArrayList<>();
		for (String line : source) {
			if (lines.size() >= MAX_MOTD_LINES) {
				break;
			}
			String cleaned = cleanText(line);
			lines.add(cleaned == null ? "" : cleaned);
		}
		while (!lines.isEmpty() && lines.get(lines.size() - 1).isBlank()) {
			lines.remove(lines.size() - 1);
		}
		return lines;
	}

	/** Removes control characters and Minecraft section-sign formatting codes, trims and limits length. */
	public static String cleanText(String text) {
		if (text == null) {
			return null;
		}
		StringBuilder out = new StringBuilder(Math.min(text.length(), MAX_TEXT_LENGTH));
		for (int i = 0; i < text.length() && out.length() < MAX_TEXT_LENGTH; i++) {
			char c = text.charAt(i);
			if (c == '§') {
				i++; // skip the formatting code character as well
				continue;
			}
			if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) {
				continue;
			}
			out.append(c);
		}
		String result = out.toString().strip();
		return result.isEmpty() ? null : result;
	}

	static Instant parseInstant(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		try {
			return Instant.parse(text);
		} catch (DateTimeParseException e) {
			try {
				return OffsetDateTime.parse(text).toInstant();
			} catch (DateTimeParseException ignored) {
				return null;
			}
		}
	}

	private static Integer nonNegative(Integer value) {
		return value == null || value < 0 ? null : value;
	}

	private static Double nonNegative(Double value) {
		return value == null || value.isNaN() || value.isInfinite() || value < 0 ? null : value;
	}

	private static Double percentage(Double value) {
		Double v = nonNegative(value);
		return v == null || v > 100.0 ? null : v;
	}

	private static int intOrZero(Integer value) {
		return value == null || value < 0 ? 0 : value;
	}

	private static McapiApiException malformed(String message) {
		return new McapiApiException(McapiApiException.Kind.MALFORMED_RESPONSE, message);
	}
}
