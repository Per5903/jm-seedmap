package ru.per.jmseedmap.core;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;

public final class JsonFile {
	private JsonFile() {}

	public static void write(Path file, Gson gson, Object value) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".tmp");
		try {
			try (var writer = Files.newBufferedWriter(tmp)) {
				gson.toJson(value, writer);
			}
			try {
				Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	/** Preserve the original before allowing defaults to replace an unreadable save. */
	public static Path backup(Path file) throws IOException {
		Path copy = Files.createTempFile(file.getParent(), file.getFileName() + ".", ".bak");
		Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
		return copy;
	}
}
