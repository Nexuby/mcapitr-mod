package tr.mcapi.mod.fabric.rendering;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.ServerSummary;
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
		return Component.translatable("liveserverbrowser.availability." + availability.name().toLowerCase(Locale.ROOT));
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
		return Component.translatable("liveserverbrowser.edition." + edition.name().toLowerCase(Locale.ROOT));
	}

	public static Component error(McapiApiException error) {
		if (error.kind() == McapiApiException.Kind.RATE_LIMITED) {
			return error.retryAfter()
					.map(delay -> (Component) Component.translatable("liveserverbrowser.error.rate_limited", Math.max(1, ceilSeconds(delay))))
					.orElseGet(() -> Component.translatable("liveserverbrowser.error.rate_limited_unknown"));
		}
		return Component.translatable("liveserverbrowser.error." + error.kind().name().toLowerCase(Locale.ROOT));
	}

	/** True when the failure is about reaching MCAPI.TR rather than an answer about the server itself. */
	public static boolean isApiSideProblem(McapiApiException error) {
		return error.kind() != McapiApiException.Kind.NOT_FOUND && error.kind() != McapiApiException.Kind.BAD_REQUEST;
	}

	public static Component reason(String reasonCode) {
		if (reasonCode != null && KNOWN_REASONS.contains(reasonCode)) {
			return Component.translatable("liveserverbrowser.reason." + reasonCode);
		}
		return Component.translatable("liveserverbrowser.reason.unknown", reasonCode == null ? "-" : reasonCode);
	}

	public static Component relativeTime(Instant then, Instant now) {
		DisplayFormat.RelativeTime relative = DisplayFormat.relative(Duration.between(then, now));
		String key = switch (relative.unit()) {
			case SECONDS -> "liveserverbrowser.time.seconds_ago";
			case MINUTES -> "liveserverbrowser.time.minutes_ago";
			case HOURS -> "liveserverbrowser.time.hours_ago";
			case DAYS -> "liveserverbrowser.time.days_ago";
		};
		return Component.translatable(key, relative.value());
	}

	/** Play time such as "2 h 15 min" or "45 min" (under a minute shows as "0 min"). */
	public static Component duration(Duration duration) {
		long minutes = Math.max(0, duration.toMinutes());
		return minutes >= 60
				? Component.translatable("liveserverbrowser.time.hours_minutes", minutes / 60, minutes % 60)
				: Component.translatable("liveserverbrowser.time.minutes", minutes);
	}

	public static Component percent(double value, Locale locale) {
		return Component.translatable("liveserverbrowser.format.percent", DisplayFormat.oneDecimal(value, locale));
	}

	/** "12 / 50 players | 1.21 | Java | checked 3 min ago" for list rows. */
	public static String summaryLine(ServerSummary server, Locale locale, Instant now) {
		return summaryLine(server, locale, now, null);
	}

	/** Same line with {@code afterPlayers} right after the player count, where a cut-off row still shows it. */
	public static String summaryLine(ServerSummary server, Locale locale, Instant now, String afterPlayers) {
		StringBuilder line = new StringBuilder();
		if (server.playersOnline() != null) {
			String max = server.playersMax() == null ? unknown().getString() : DisplayFormat.integer(server.playersMax(), locale);
			line.append(Component.translatable("liveserverbrowser.discover.row.players",
					DisplayFormat.integer(server.playersOnline(), locale), max).getString());
		} else {
			line.append(Component.translatable("liveserverbrowser.discover.row.players_unknown").getString());
		}
		if (afterPlayers != null) {
			line.append("  |  ").append(afterPlayers);
		}
		if (server.version() != null) {
			line.append("  |  ").append(server.version());
		}
		line.append("  |  ").append(edition(server.edition()).getString());
		if (server.checkedAt() != null) {
			line.append("  |  ").append(Component.translatable("liveserverbrowser.discover.row.checked",
					relativeTime(server.checkedAt(), now)).getString());
		}
		return line.toString();
	}

	/** Cuts {@code text} to {@code maxWidth} pixels and marks the cut with an ellipsis, so a shortened port never looks real. */
	public static String fit(Font font, String text, int maxWidth) {
		if (text == null || text.isEmpty() || font.width(text) <= maxWidth) {
			return text == null ? "" : text;
		}
		String ellipsis = "…";
		int room = maxWidth - font.width(ellipsis);
		return room <= 0 ? "" : font.plainSubstrByWidth(text, room) + ellipsis;
	}

	/** Tooltips are wrapped; vanilla draws a long single-line tooltip past the screen edges. */
	public static final int TOOLTIP_WIDTH = 220;

	public static List<FormattedCharSequence> tooltipLines(Font font, Component text) {
		return font.split(text, TOOLTIP_WIDTH);
	}

	public static Component unknown() {
		return Component.translatable("liveserverbrowser.format.unknown");
	}

	private static long ceilSeconds(Duration duration) {
		long seconds = duration.getSeconds();
		return duration.getNano() > 0 ? seconds + 1 : seconds;
	}
}
