package tr.mcapi.mod.infrastructure.storage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads and writes one small JSON file. Writes go to a temporary file in the same directory and are then moved
 * over the target, so a crash never leaves a half-written file. A file that cannot be read is renamed to
 * {@code <name>.corrupt-<epochSeconds>} so the player's data is kept for inspection.
 */
public final class JsonFileStore {
	/** Files larger than this are treated as corrupt instead of being read into memory. */
	public static final long MAX_FILE_BYTES = 512 * 1024;

	private final Path file;
	private final Clock clock;

	public JsonFileStore(Path file, Clock clock) {
		this.file = Objects.requireNonNull(file, "file");
		this.clock = Objects.requireNonNull(clock, "clock");
	}

	public Path file() {
		return file;
	}

	/** Returns the file content, or empty when the file does not exist. */
	public Optional<String> read() throws IOException {
		if (!Files.exists(file)) {
			return Optional.empty();
		}
		if (Files.size(file) > MAX_FILE_BYTES) {
			throw new IOException("file too large: " + file.getFileName());
		}
		return Optional.of(Files.readString(file, StandardCharsets.UTF_8));
	}

	public void write(String content) throws IOException {
		Path dir = file.toAbsolutePath().getParent();
		Files.createDirectories(dir);
		Path temp = Files.createTempFile(dir, file.getFileName().toString(), ".tmp");
		try {
			Files.writeString(temp, content, StandardCharsets.UTF_8);
			try {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/** Moves an unreadable file aside and returns where it went (or empty if it could not be moved). */
	public Optional<Path> quarantine() {
		Path target = file.resolveSibling(file.getFileName() + ".corrupt-" + clock.instant().getEpochSecond());
		try {
			Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
			return Optional.of(target);
		} catch (IOException e) {
			return Optional.empty();
		}
	}
}
