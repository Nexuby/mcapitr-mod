package tr.mcapi.mod.ui;

import java.text.NumberFormat;
import java.time.Duration;
import java.util.Locale;

/** Locale-aware number formatting and relative-time bucketing for UI text. */
public final class DisplayFormat {
	public enum TimeUnit { SECONDS, MINUTES, HOURS, DAYS }

	public record RelativeTime(TimeUnit unit, long value) {
	}

	private DisplayFormat() {
	}

	/** Minecraft language code (for example {@code tr_tr}) to a Java locale. Unknown codes fall back to English. */
	public static Locale localeFor(String languageCode) {
		if (languageCode == null || languageCode.isBlank()) {
			return Locale.ENGLISH;
		}
		String tag = languageCode.replace('_', '-');
		Locale locale = Locale.forLanguageTag(tag);
		return locale.getLanguage().isEmpty() ? Locale.ENGLISH : locale;
	}

	public static String integer(long value, Locale locale) {
		return NumberFormat.getIntegerInstance(locale).format(value);
	}

	/** Rounds to a whole number; averages are shown without false precision. */
	public static String rounded(double value, Locale locale) {
		return integer(Math.round(value), locale);
	}

	/** One decimal place at most, for percentages. */
	public static String oneDecimal(double value, Locale locale) {
		NumberFormat format = NumberFormat.getNumberInstance(locale);
		format.setMaximumFractionDigits(1);
		format.setMinimumFractionDigits(0);
		return format.format(value);
	}

	/** Chooses the largest whole unit; negative durations (clock skew) count as zero seconds. */
	public static RelativeTime relative(Duration elapsed) {
		long seconds = Math.max(0, elapsed.getSeconds());
		if (seconds < 60) {
			return new RelativeTime(TimeUnit.SECONDS, seconds);
		}
		if (seconds < 3600) {
			return new RelativeTime(TimeUnit.MINUTES, seconds / 60);
		}
		if (seconds < 86400) {
			return new RelativeTime(TimeUnit.HOURS, seconds / 3600);
		}
		return new RelativeTime(TimeUnit.DAYS, seconds / 86400);
	}

	/** Smallest "nice" axis maximum (1, 2 or 5 times a power of ten) that is at least {@code value}; 10 for 0. */
	public static long niceCeiling(double value) {
		if (!(value > 0) || Double.isInfinite(value)) {
			return 10;
		}
		double magnitude = Math.pow(10, Math.floor(Math.log10(value)));
		for (int step : new int[] {1, 2, 5, 10}) {
			double candidate = step * magnitude;
			if (candidate >= value) {
				return Math.max(1, (long) Math.ceil(candidate));
			}
		}
		return (long) Math.ceil(10 * magnitude);
	}
}
