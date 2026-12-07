package tr.mcapi.mod.domain.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tr.mcapi.mod.infrastructure.storage.JsonFileStore;
import tr.mcapi.mod.testsupport.MutableClock;

class SessionHistoryRepositoryTest {
	@TempDir
	Path dir;

	private final MutableClock clock = MutableClock.atEpochSecond(1_780_000_000L);
	private final List<String> warnings = new ArrayList<>();

	private SessionHistoryRepository repository() {
		SessionHistoryRepository repo = new SessionHistoryRepository(new JsonFileStore(dir.resolve("sessions.json"), clock),
				Runnable::run, clock, warnings::add);
		repo.load();
		return repo;
	}

	@Test
	void sessionsAreRecordedAndTotalled() {
		SessionHistoryRepository repo = repository();
		repo.start("play.example.net");
		clock.advance(Duration.ofMinutes(30));
		assertTrue(repo.end().isPresent());
		repo.start("PLAY.example.net");
		clock.advance(Duration.ofMinutes(10));
		repo.end();
		repo.start("other.example.org");
		clock.advance(Duration.ofMinutes(5));
		repo.end();

		SessionHistoryRepository reloaded = repository();
		assertEquals(3, reloaded.recent().size());
		assertEquals("other.example.org", reloaded.recent().get(0).address());
		assertEquals(2, reloaded.totals().size());
		assertEquals(Duration.ofMinutes(40), reloaded.totals().get(0).total());
		assertEquals("PLAY.example.net", reloaded.totals().get(0).address());
		assertTrue(warnings.isEmpty());
	}

	@Test
	void veryShortSessionsAndEndWithoutStartAreIgnored() {
		SessionHistoryRepository repo = repository();
		assertFalse(repo.end().isPresent());
		repo.start("play.example.net");
		clock.advance(Duration.ofSeconds(2));
		assertFalse(repo.end().isPresent());
		assertTrue(repo.recent().isEmpty());
		assertFalse(Files.exists(dir.resolve("sessions.json")));
	}

	@Test
	void startingAgainClosesTheOpenSession() {
		SessionHistoryRepository repo = repository();
		repo.start("a.example.net");
		clock.advance(Duration.ofMinutes(1));
		repo.start("b.example.net");
		clock.advance(Duration.ofMinutes(2));
		repo.end();
		assertEquals(List.of("b.example.net", "a.example.net"), repo.recent().stream().map(SessionHistoryRepository.Session::address).toList());
	}

	@Test
	void historyIsBoundedAndClearable() {
		SessionHistoryRepository repo = repository();
		for (int i = 0; i < SessionHistoryRepository.MAX_SESSIONS + 5; i++) {
			repo.start("s" + i + ".example.net");
			clock.advance(Duration.ofMinutes(1));
			repo.end();
		}
		assertEquals(SessionHistoryRepository.MAX_SESSIONS, repo.recent().size());
		repo.clear();
		assertTrue(repository().recent().isEmpty());
		assertTrue(repository().totals().isEmpty());
	}

	@Test
	void corruptFileStartsEmptyAndInvalidEntriesAreSkipped() throws Exception {
		Files.writeString(dir.resolve("sessions.json"), """
				{"schema_version":1,"sessions":[
				  {"address":"ok.example.net","start":"2026-12-01T10:00:00Z","end":"2026-12-01T11:00:00Z"},
				  {"address":"bad.example.net","start":"2026-12-01T12:00:00Z","end":"2026-12-01T11:00:00Z"},
				  {"address":"","start":"2026-12-01T10:00:00Z","end":"2026-12-01T11:00:00Z"},
				  {"address":"x.example.net","start":"yesterday","end":"2026-12-01T11:00:00Z"}
				],"totals":[{"address":"ok.example.net","seconds":-5,"last_played":"2026-12-01T11:00:00Z"}]}
				""", StandardCharsets.UTF_8);
		SessionHistoryRepository repo = repository();
		assertEquals(1, repo.recent().size());
		assertTrue(repo.totals().isEmpty());

		Files.writeString(dir.resolve("sessions.json"), "[1,2", StandardCharsets.UTF_8);
		assertTrue(repository().recent().isEmpty());
		assertEquals(1, warnings.size());
	}
}
