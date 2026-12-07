package tr.mcapi.mod.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;

import tr.mcapi.mod.api.exception.McapiApiException;
import tr.mcapi.mod.domain.model.Availability;
import tr.mcapi.mod.domain.model.Edition;

/**
 * Checks the Fabric module's language files: same keys in every language, same placeholders per key, and every
 * key the code can ask for exists. Placeholders follow Minecraft's TranslatableContents pattern
 * {@code %(?:(\d+)\$)?([A-Za-z%]|$)}, where {@code %%} is a literal percent sign.
 */
class TranslationParityTest {
	private static final List<String> LANGUAGES = List.of("en_us", "tr_tr");
	/** {@code reason_code} enum from the OpenAPI ServerStatus schema (2026-12-06). */
	private static final List<String> REASON_CODES = List.of("PRIVATE_TARGET", "DNS_NO_RECORD", "DNS_TIMEOUT", "DNS_ERROR",
			"SRV_UNAVAILABLE", "SRV_LOOKUP_ERROR", "CONNECTION_REFUSED", "CONNECTION_CLOSED", "NETWORK_ERROR", "TIMEOUT",
			"UDP_NO_RESPONSE", "INVALID_RESPONSE");
	private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?([A-Za-z%]|$)");
	private static final Pattern KEY_LITERAL = Pattern.compile("\"(liveserverbrowser\\.[a-z0-9_.]+[a-z0-9_])\"");

	private static Path langDir() {
		String dir = System.getProperty("mcapi.langDir");
		assertNotNull(dir, "mcapi.langDir system property is set by Gradle");
		Path path = Path.of(dir);
		assertTrue(Files.isDirectory(path), "language directory exists: " + path);
		return path;
	}

	private static Map<String, String> load(String language) throws IOException {
		Path file = langDir().resolve(language + ".json");
		Type type = new TypeToken<Map<String, String>>() { }.getType();
		Map<String, String> map = new Gson().fromJson(Files.readString(file, StandardCharsets.UTF_8), type);
		assertNotNull(map, file + " is valid JSON");
		return map;
	}

	private static List<String> placeholders(String text) {
		List<String> result = new ArrayList<>();
		Matcher matcher = PLACEHOLDER.matcher(text);
		int index = 0;
		while (matcher.find()) {
			String conversion = matcher.group(2);
			if ("%".equals(conversion)) {
				continue;
			}
			String position = matcher.group(1) != null ? matcher.group(1) : Integer.toString(++index);
			result.add(position + ":" + conversion);
		}
		result.sort(String::compareTo);
		return result;
	}

	@Test
	void allLanguagesHaveTheSameKeys() throws IOException {
		Set<String> reference = new TreeSet<>(load("en_us").keySet());
		for (String language : LANGUAGES) {
			assertEquals(reference, new TreeSet<>(load(language).keySet()), "keys of " + language);
		}
	}

	@Test
	void placeholdersMatchPerKey() throws IOException {
		Map<String, String> reference = load("en_us");
		for (String language : LANGUAGES) {
			Map<String, String> translations = load(language);
			for (Map.Entry<String, String> entry : reference.entrySet()) {
				String translated = translations.get(entry.getKey());
				assertEquals(placeholders(entry.getValue()), placeholders(translated), language + " " + entry.getKey());
				assertFalse(translated.isBlank(), language + " " + entry.getKey() + " is empty");
			}
		}
	}

	@Test
	void keysBuiltFromEnumsExist() throws IOException {
		Map<String, String> en = load("en_us");
		for (McapiApiException.Kind kind : McapiApiException.Kind.values()) {
			assertTrue(en.containsKey("liveserverbrowser.error." + kind.name().toLowerCase(Locale.ROOT)), kind.name());
		}
		for (Availability availability : Availability.values()) {
			assertTrue(en.containsKey("liveserverbrowser.availability." + availability.name().toLowerCase(Locale.ROOT)), availability.name());
		}
		for (Edition edition : Edition.values()) {
			assertTrue(en.containsKey("liveserverbrowser.edition." + edition.name().toLowerCase(Locale.ROOT)), edition.name());
		}
		for (String reason : REASON_CODES) {
			assertTrue(en.containsKey("liveserverbrowser.reason." + reason), reason);
		}
	}

	@Test
	void everyKeyLiteralInFabricSourcesExists() throws IOException {
		Path sources = langDir().resolve("../../../../../client/java").normalize();
		assertTrue(Files.isDirectory(sources), "Fabric client sources exist: " + sources);
		Map<String, String> en = load("en_us");
		Set<String> missing = new TreeSet<>();
		int found = 0;
		try (Stream<Path> files = Files.walk(sources)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				Matcher matcher = KEY_LITERAL.matcher(Files.readString(file, StandardCharsets.UTF_8));
				while (matcher.find()) {
					found++;
					if (!en.containsKey(matcher.group(1))) {
						missing.add(matcher.group(1));
					}
				}
			}
		}
		assertTrue(found > 0, "key literals were found in the sources");
		assertTrue(missing.isEmpty(), "missing translation keys: " + missing);
	}
}
