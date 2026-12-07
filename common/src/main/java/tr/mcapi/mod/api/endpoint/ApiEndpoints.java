package tr.mcapi.mod.api.endpoint;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.HistoryPeriod;
import tr.mcapi.mod.validation.ServerAddress;

/**
 * Builds request URIs for the endpoints verified in docs/TECHNICAL_DECISIONS.md. Path segments are
 * percent-encoded; query values come only from enums and validated integers.
 */
public final class ApiEndpoints {
	/** {@code limit} bounds for {@code GET /servers} from the OpenAPI contract. */
	public static final int SERVERS_MIN_LIMIT = 1;
	public static final int SERVERS_MAX_LIMIT = 100;

	public enum ServerSort {
		ID("id"), PLAYERS("players"), RECENT("recent");

		private final String apiValue;

		ServerSort(String apiValue) {
			this.apiValue = apiValue;
		}

		public String apiValue() {
			return apiValue;
		}
	}

	private final String base;

	public ApiEndpoints(URI baseUri) {
		Objects.requireNonNull(baseUri, "baseUri");
		String text = baseUri.toString();
		this.base = text.endsWith("/") ? text.substring(0, text.length() - 1) : text;
	}

	/** {@code GET /servers?limit=&page=&sort=} (numbered page mode; never combined with a cursor). */
	public URI servers(int page, int limit, ServerSort sort) {
		if (page < 1) {
			throw new IllegalArgumentException("page must be >= 1");
		}
		if (limit < SERVERS_MIN_LIMIT || limit > SERVERS_MAX_LIMIT) {
			throw new IllegalArgumentException("limit out of range");
		}
		Objects.requireNonNull(sort, "sort");
		return URI.create(base + "/servers?limit=" + limit + "&page=" + page + "&sort=" + sort.apiValue());
	}

	/** {@code GET /status/{address}}, with {@code edition=java|bedrock} when the edition is known. */
	public URI status(ServerAddress address, Edition edition) {
		Objects.requireNonNull(address, "address");
		Objects.requireNonNull(edition, "edition");
		String path = base + "/status/" + encodePathSegment(address.toApiAddress(edition.defaultPort()));
		return switch (edition) {
			case JAVA -> URI.create(path + "?edition=java");
			case BEDROCK -> URI.create(path + "?edition=bedrock");
			case UNKNOWN -> URI.create(path);
		};
	}

	/** {@code GET /history/{address}?period=}, with {@code bedrock=true} for Bedrock servers. */
	public URI history(ServerAddress address, Edition edition, HistoryPeriod period) {
		Objects.requireNonNull(address, "address");
		Objects.requireNonNull(edition, "edition");
		Objects.requireNonNull(period, "period");
		String path = base + "/history/" + encodePathSegment(address.toApiAddress(edition.defaultPort()))
				+ "?period=" + period.apiValue();
		return URI.create(edition == Edition.BEDROCK ? path + "&bedrock=true" : path);
	}

	/**
	 * Percent-encodes one RFC 3986 path segment. Unreserved characters and {@code ':'} (allowed in a segment and
	 * used as in the API documentation examples) stay as they are; everything else is UTF-8 percent-encoded.
	 */
	public static String encodePathSegment(String segment) {
		StringBuilder out = new StringBuilder(segment.length() + 8);
		for (byte b : segment.getBytes(StandardCharsets.UTF_8)) {
			int c = b & 0xFF;
			boolean keep = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
					|| c == '-' || c == '.' || c == '_' || c == '~' || c == ':';
			if (keep) {
				out.append((char) c);
			} else {
				out.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
						.append(Character.toUpperCase(Character.forDigit(c & 0xF, 16)));
			}
		}
		return out.toString();
	}
}
