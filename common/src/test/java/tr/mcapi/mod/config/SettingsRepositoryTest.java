package tr.mcapi.mod.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tr.mcapi.mod.infrastructure.storage.JsonFileStore;
import tr.mcapi.mod.testsupport.MutableClock;

class SettingsRepositoryTest {
	@TempDir
	Path dir;

	private final MutableClock clock = MutableClock.atEpochSecond(1_780_000_000L);
	private final List<String> warnings = new ArrayList<>();

	private SettingsRepository repository() {
		SettingsRepository repo = new SettingsRepository(new JsonFileStore(dir.resolve("config.json"), clock), Runnable::run, warnings::add);
		repo.load();
		return repo;
	}

	@Test
	void optionalFeaturesAreOffByDefault() {
		ModSettings settings = repository().settings();
		assertFalse(settings.notificationsEnabled());
		assertFalse(settings.hudEnabled());
		assertFalse(settings.sessionHistoryEnabled());
		assertTrue(settings.multiplayerButton());
		assertEquals(ModSettings.DEFAULT_NOTIFICATION_INTERVAL_SECONDS, settings.notificationIntervalSeconds());
	}

	@Test
	void changesPersistAndReload() {
		SettingsRepository repo = repository();
		repo.settings().setHudEnabled(true);
		repo.settings().setHudPosition(ModSettings.HudPosition.BOTTOM_LEFT);
		repo.settings().setNotificationsEnabled(true);
		repo.settings().setNotificationIntervalSeconds(300);
		repo.settings().setSessionHistoryEnabled(true);
		repo.save();

		ModSettings reloaded = repository().settings();
		assertTrue(reloaded.hudEnabled());
		assertEquals(ModSettings.HudPosition.BOTTOM_LEFT, reloaded.hudPosition());
		assertTrue(reloaded.notificationsEnabled());
		assertEquals(300, reloaded.notificationIntervalSeconds());
		assertTrue(reloaded.sessionHistoryEnabled());
		assertTrue(warnings.isEmpty());
	}

	@Test
	void outOfRangeAndUnknownValuesAreClampedOrDefaulted() throws Exception {
		Files.writeString(dir.resolve("config.json"), """
				{"schema_version":1,
				 "notifications":{"enabled":true,"interval_seconds":5},
				 "hud":{"position":"middle","scale":9999,"opacity":-4},
				 "extra":{"ignored":true}}
				""", StandardCharsets.UTF_8);
		ModSettings settings = repository().settings();
		assertTrue(settings.notificationsEnabled());
		assertEquals(ModSettings.MIN_NOTIFICATION_INTERVAL_SECONDS, settings.notificationIntervalSeconds());
		assertEquals(ModSettings.HudPosition.TOP_LEFT, settings.hudPosition());
		assertEquals(ModSettings.MAX_HUD_SCALE, settings.hudScale());
		assertEquals(ModSettings.MIN_HUD_OPACITY, settings.hudOpacity());
		assertFalse(settings.hudEnabled());
		assertTrue(warnings.isEmpty());
	}

	@Test
	void corruptOrNewerFileIsMovedAsideAndDefaultsUsed() throws Exception {
		Files.writeString(dir.resolve("config.json"), "{not json", StandardCharsets.UTF_8);
		assertFalse(repository().settings().hudEnabled());
		assertEquals(1, warnings.size());
		try (Stream<Path> files = Files.list(dir)) {
			assertTrue(files.anyMatch(p -> p.getFileName().toString().startsWith("config.json.corrupt-")));
		}

		Files.writeString(dir.resolve("config.json"), "{\"schema_version\":99,\"hud\":{\"enabled\":true}}", StandardCharsets.UTF_8);
		clock.advance(java.time.Duration.ofSeconds(1));
		assertFalse(repository().settings().hudEnabled());
		assertEquals(2, warnings.size());
	}

	@Test
	void resetRestoresDefaults() {
		SettingsRepository repo = repository();
		repo.settings().setHudEnabled(true);
		repo.save();
		repo.reset();
		assertFalse(repo.settings().hudEnabled());
		assertFalse(repository().settings().hudEnabled());
	}
}
