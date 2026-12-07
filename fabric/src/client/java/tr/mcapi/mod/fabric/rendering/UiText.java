package tr.mcapi.mod.fabric.rendering;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.ui.DisplayFormat;

/** Translated text and colours shared by the MCAPI.TR screens. All visible text goes through language files. */
public final class UiText {
	public static final int WHITE = 0xFFFFFFFF;
	public static final int GRAY = 0xFFA0A0A0;
	public static final int DARK_GRAY = 0xFF6E6E6E;
	public static final int GREEN = 0xFF55FF55;
	public static final int YELLOW = 0xFFFFFF55;
	public static final int RED = 0xFFFF5555;
	public static final int ACCENT = 0xFF4FC3F7;
	public static final int PANEL = 0x66000000;

	/** {@code reason_code} values from the OpenAPI contract; anything else is shown as a raw code. */
	private static final Set<String> KNOWN_REASONS = Set.of("PRIVATE_TARGET", "DNS_NO_RECORD", "DNS_TIMEOUT", "DNS_ERROR",
			"SRV_UNAVAILABLE", "SRV_LOOKUP_ERROR", "CONNECTION_REFUSED", "CONNECTION_CLOSED", "NETWORK_ERROR", "TIMEOUT",
			"UDP_NO_RESPONSE", "INVALID_RESPONSE");

	private UiText() {
	}

	public static Locale locale(Minecraft minecraft) {
		return DisplayFormat.localeFor(minecraft.getLanguageManager().getSelected());
	}

	public static Component availability(Availability availability) {
		return Component.translatable("mcapitr.availability." + availability.name().toLowerCase(Locale.ROOT));
	}

	public static int availabilityColor(Availability availability) {
		return switch (availability) {
			case ONLINE -> GREEN;
			case STALE -> YELLOW;
			case OFFLINE -> RED;
			case UNKNOWN -> GRAY;
		};
	}

	public static Component edition(Edition edition) {
		return Component.translatable("mcapitr.edition." + edition.name().toLowerCase(Locale.ROOT));
	}

	public static Component error(McapiApiException error) {
		if (error.kind() == McapiApiException.Kind.RATE_LIMITED) {
			return error.retryAfter()
					.map(delay -> (Component) Component.translatable("mcapitr.error.rate_limited", Math.max(1, ceilSeconds(delay))))
					.orElseGet(() -> Component.translatable("mcapitr.error.rate_limited_unknown"));
		}
		return Component.translatable("mcapitr.error." + error.kind().name().toLowerCase(Locale.ROOT));
	}

	/** True when the failure is about reaching MCAPI.TR rather than an answer about the server itself. */
	public static boolean isApiSideProblem(McapiApiException error) {
		return error.kind() != McapiApiException.Kind.NOT_FOUND && error.kind() != McapiApiException.Kind.BAD_REQUEST;
	}

	public static Component reason(String reasonCode) {
		if (reasonCode != null && KNOWN_REASONS.contains(reasonCode)) {
			return Component.translatable("mcapitr.reason." + reasonCode);
		}
		return Component.translatable("mcapitr.reason.unknown", reasonCode == null ? "-" : reasonCode);
	}

	public static Component relativeTime(Instant then, Instant now) {
		DisplayFormat.RelativeTime relative = DisplayFormat.relative(Duration.between(then, now));
		String key = switch (relative.unit()) {
			case SECONDS -> "mcapitr.time.seconds_ago";
			case MINUTES -> "mcapitr.time.minutes_ago";
			case HOURS -> "mcapitr.time.hours_ago";
			case DAYS -> "mcapitr.time.days_ago";
		};
		return Component.translatable(key, relative.value());
	}

	public static Component percent(double value, Locale locale) {
		return Component.translatable("mcapitr.format.percent", DisplayFormat.oneDecimal(value, locale));
	}

	public static Component unknown() {
		return Component.translatable("mcapitr.format.unknown");
	}

	private static long ceilSeconds(Duration duration) {
		long seconds = duration.getSeconds();
		return duration.getNano() > 0 ? seconds + 1 : seconds;
	}
}
