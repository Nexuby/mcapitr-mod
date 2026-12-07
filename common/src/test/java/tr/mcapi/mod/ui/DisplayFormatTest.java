package tr.mcapi.mod.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.util.Locale;

import org.junit.jupiter.api.Test;

class DisplayFormatTest {
	@Test
	void mapsMinecraftLanguageCodes() {
		assertEquals("tr", DisplayFormat.localeFor("tr_tr").getLanguage());
		assertEquals("en", DisplayFormat.localeFor("en_us").getLanguage());
		assertEquals(Locale.ENGLISH, DisplayFormat.localeFor(null));
		assertEquals(Locale.ENGLISH, DisplayFormat.localeFor(""));
	}

	@Test
	void formatsNumbersPerLocale() {
		assertEquals("1,519,500", DisplayFormat.integer(1_519_500, Locale.forLanguageTag("en-US")));
		assertEquals("1.519.500", DisplayFormat.integer(1_519_500, Locale.forLanguageTag("tr-TR")));
		assertEquals("74,533", DisplayFormat.rounded(74532.6, Locale.forLanguageTag("en-US")));
		assertEquals("99,5", DisplayFormat.oneDecimal(99.46, Locale.forLanguageTag("tr-TR")));
		assertEquals("100", DisplayFormat.oneDecimal(100.0, Locale.forLanguageTag("en-US")));
	}

	@Test
	void picksRelativeTimeUnit() {
		assertEquals(new DisplayFormat.RelativeTime(DisplayFormat.TimeUnit.SECONDS, 0), DisplayFormat.relative(Duration.ofSeconds(-5)));
		assertEquals(new DisplayFormat.RelativeTime(DisplayFormat.TimeUnit.SECONDS, 59), DisplayFormat.relative(Duration.ofSeconds(59)));
		assertEquals(new DisplayFormat.RelativeTime(DisplayFormat.TimeUnit.MINUTES, 9), DisplayFormat.relative(Duration.ofSeconds(599)));
		assertEquals(new DisplayFormat.RelativeTime(DisplayFormat.TimeUnit.HOURS, 23), DisplayFormat.relative(Duration.ofHours(23).plusMinutes(59)));
		assertEquals(new DisplayFormat.RelativeTime(DisplayFormat.TimeUnit.DAYS, 3), DisplayFormat.relative(Duration.ofDays(3)));
	}

	@Test
	void niceCeilingForChartAxis() {
		assertEquals(10, DisplayFormat.niceCeiling(0));
		assertEquals(1, DisplayFormat.niceCeiling(0.4));
		assertEquals(10, DisplayFormat.niceCeiling(7));
		assertEquals(20, DisplayFormat.niceCeiling(12));
		assertEquals(50, DisplayFormat.niceCeiling(50));
		assertEquals(200_000, DisplayFormat.niceCeiling(102_906));
		assertEquals(10, DisplayFormat.niceCeiling(Double.NaN));
	}
}
