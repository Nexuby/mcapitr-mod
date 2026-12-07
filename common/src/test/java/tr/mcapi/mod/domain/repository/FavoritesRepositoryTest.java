package tr.mcapi.mod.domain.repository;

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

import tr.mcapi.mod.domain.model.Edition;
import tr.mcapi.mod.domain.model.Favorite;
import tr.mcapi.mod.infrastructure.storage.JsonFileStore;
import tr.mcapi.mod.testsupport.MutableClock;
import tr.mcapi.mod.validation.ServerAddress;

class FavoritesRepositoryTest {
	@TempDir
	Path dir;

	private final MutableClock clock = MutableClock.atEpochSecond(1_780_000_000L);
	private final List<String> warnings = new ArrayList<>();

	/** Runs saves on the calling thread so the file is written before the assertion. */
	private FavoritesRepository repository() {
		FavoritesRepository repo = new FavoritesRepository(new JsonFileStore(dir.resolve("favorites.json"), clock),
				Runnable::run, clock, warnings::add);
		repo.load();
		return repo;
	}

	@Test
	void addPersistsAndReloads() throws Exception {
		FavoritesRepository repo = repository();
		assertEquals(FavoritesRepository.AddResult.ADDED, repo.add(ServerAddress.parse("play.example.net"), Edition.JAVA, "  Example  "));
		assertEquals(FavoritesRepository.AddResult.ADDED, repo.add(ServerAddress.parse("pe.example.net:19132"), Edition.BEDROCK, null));

		List<Favorite> reloaded = repository().list();
		assertEquals(2, reloaded.size());
		assertEquals("Example", reloaded.get(0).displayName());
		assertEquals(Edition.BEDROCK, reloaded.get(1).edition());
		assertEquals(clock.instant(), reloaded.get(0).addedAt());
		assertTrue(warnings.isEmpty());
	}

	@Test
	void duplicatesAreDetectedWithDefaultPortNormalised() throws Exception {
		FavoritesRepository repo = repository();
		repo.add(ServerAddress.parse("play.example.net"), Edition.JAVA, null);
		assertEquals(FavoritesRepository.AddResult.DUPLICATE, repo.add(ServerAddress.parse("play.example.net:25565"), Edition.JAVA, null));
		assertEquals(FavoritesRepository.AddResult.DUPLICATE, repo.add(ServerAddress.parse("play.example.net"), Edition.UNKNOWN, null));
		assertEquals(FavoritesRepository.AddResult.ADDED, repo.add(ServerAddress.parse("play.example.net"), Edition.BEDROCK, null));
		assertTrue(repo.contains(ServerAddress.parse("play.example.net:25565"), Edition.JAVA));
	}

	@Test
	void refusesMoreThanTheLimit() throws Exception {
		FavoritesRepository repo = repository();
		for (int i = 0; i < FavoritesRepository.MAX_FAVORITES; i++) {
			assertEquals(FavoritesRepository.AddResult.ADDED, repo.add(ServerAddress.parse("s" + i + ".example.net"), Edition.JAVA, null));
		}
		assertEquals(FavoritesRepository.AddResult.FULL, repo.add(ServerAddress.parse("extra.example.net"), Edition.JAVA, null));
	}

	@Test
	void moveAndRemove() throws Exception {
		FavoritesRepository repo = repository();
		ServerAddress a = ServerAddress.parse("a.example.net");
		ServerAddress b = ServerAddress.parse("b.example.net");
		repo.add(a, Edition.JAVA, null);
		repo.add(b, Edition.JAVA, null);

		assertFalse(repo.move(a, Edition.JAVA, -1), "first entry cannot move up");
		assertTrue(repo.move(b, Edition.JAVA, -1));
		assertEquals("b.example.net", repository().list().get(0).address().toDisplayString());

		assertTrue(repo.remove(b, Edition.JAVA));
		assertFalse(repo.remove(b, Edition.JAVA));
		assertEquals(1, repository().list().size());
	}

	@Test
	void corruptFileIsMovedAsideAndListStartsEmpty() throws Exception {
		Files.writeString(dir.resolve("favorites.json"), "{not json", StandardCharsets.UTF_8);
		FavoritesRepository repo = repository();

		assertTrue(repo.list().isEmpty());
		assertEquals(1, warnings.size());
		assertFalse(Files.exists(dir.resolve("favorites.json")));
		try (Stream<Path> files = Files.list(dir)) {
			assertEquals(1, files.filter(p -> p.getFileName().toString().startsWith("favorites.json.corrupt-")).count());
		}
	}

	@Test
	void newerSchemaIsNotOverwritten() throws Exception {
		Files.writeString(dir.resolve("favorites.json"), "{\"schema_version\":99,\"favorites\":[]}", StandardCharsets.UTF_8);
		repository();
		assertEquals(1, warnings.size());
		assertFalse(Files.exists(dir.resolve("favorites.json")), "the newer file is kept under a .corrupt name");
	}

	@Test
	void invalidAndPrivateEntriesAreSkipped() throws Exception {
		Files.writeString(dir.resolve("favorites.json"), """
				{"schema_version":1,"favorites":[
				 {"address":"play.example.net","edition":"java","added_at":"not a date"},
				 {"address":"10.0.0.1","edition":"java"},
				 {"address":null},
				 {"address":"play.example.net:25565","edition":"java"}
				]}
				""", StandardCharsets.UTF_8);
		List<Favorite> list = repository().list();
		assertEquals(1, list.size(), "private address, missing address and duplicate are dropped");
		assertEquals(clock.instant(), list.get(0).addedAt());
	}

	@Test
	void notifyFlagPersistsAndIsLimited() throws Exception {
		FavoritesRepository repo = repository();
		for (int i = 0; i < FavoritesRepository.MAX_WATCHED + 1; i++) {
			repo.add(ServerAddress.parse("s" + i + ".example.net"), Edition.JAVA, null);
		}
		for (int i = 0; i < FavoritesRepository.MAX_WATCHED; i++) {
			assertEquals(FavoritesRepository.NotifyResult.ON, repo.setNotify(ServerAddress.parse("s" + i + ".example.net"), Edition.JAVA, true));
		}
		ServerAddress last = ServerAddress.parse("s" + FavoritesRepository.MAX_WATCHED + ".example.net");
		assertEquals(FavoritesRepository.NotifyResult.LIMIT, repo.setNotify(last, Edition.JAVA, true));
		assertEquals(FavoritesRepository.NotifyResult.OFF, repo.setNotify(ServerAddress.parse("s0.example.net"), Edition.JAVA, false));
		assertEquals(FavoritesRepository.NotifyResult.ON, repo.setNotify(last, Edition.JAVA, true));
		assertEquals(FavoritesRepository.NotifyResult.MISSING, repo.setNotify(ServerAddress.parse("none.example.net"), Edition.JAVA, true));

		FavoritesRepository reloaded = repository();
		assertEquals(FavoritesRepository.MAX_WATCHED, reloaded.watched().size());
		assertFalse(reloaded.list().get(0).notifications());
		assertTrue(reloaded.list().get(FavoritesRepository.MAX_WATCHED).notifications());
	}

	@Test
	void schemaOneFileLoadsWithNotificationsOff() throws Exception {
		Files.writeString(dir.resolve("favorites.json"),
				"{\"schema_version\":1,\"favorites\":[{\"address\":\"play.example.net\",\"edition\":\"java\"}]}",
				StandardCharsets.UTF_8);
		FavoritesRepository repo = repository();
		assertEquals(1, repo.list().size());
		assertFalse(repo.list().get(0).notifications());
		assertTrue(repo.watched().isEmpty());
	}
}
