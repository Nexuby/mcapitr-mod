package tr.mcapi.mod.infrastructure.http;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** Parses the HTTP {@code Retry-After} header (delay in seconds or an HTTP date). */
public final class RetryAfter {
	private static final long MAX_SECONDS = 24 * 60 * 60;

	private RetryAfter() {
	}

	public static Optional<Duration> parse(String value, Instant now) {
		if (value == null) {
			return Optional.empty();
		}
		String text = value.strip();
		if (text.isEmpty()) {
			return Optional.empty();
		}
		if (text.chars().allMatch(Character::isDigit)) {
			if (text.length() > 6) {
				return Optional.of(Duration.ofSeconds(MAX_SECONDS));
			}
			return Optional.of(Duration.ofSeconds(Math.min(Long.parseLong(text), MAX_SECONDS)));
		}
		try {
			Instant at = ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
			Duration delay = Duration.between(now, at);
			if (delay.isNegative()) {
				return Optional.of(Duration.ZERO);
			}
			return Optional.of(delay.compareTo(Duration.ofSeconds(MAX_SECONDS)) > 0 ? Duration.ofSeconds(MAX_SECONDS) : delay);
		} catch (DateTimeParseException e) {
			return Optional.empty();
		}
	}
}
