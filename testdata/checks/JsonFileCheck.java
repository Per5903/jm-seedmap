package ru.per.jmseedmap.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSerializer;
import java.nio.file.Files;
import java.util.Map;

public final class JsonFileCheck {
	private record Broken(int value) {}

	public static void main(String[] args) throws Exception {
		var folder = Files.createTempDirectory("seedmap-json-");
		var file = folder.resolve("test.json");
		try {
			JsonFile.write(file, new Gson(), Map.of("name", "База"));
			var original = Files.readString(file);
			var failing = new GsonBuilder().registerTypeAdapter(Broken.class,
				(JsonSerializer<Broken>) (a, b, c) -> { throw new IllegalStateException("Test failure"); }).create();
			try {
				JsonFile.write(file, failing, new Broken(1));
				throw new AssertionError("Expected serialization failure");
			} catch (IllegalStateException expected) {
				if (!original.equals(Files.readString(file))) throw new AssertionError("Old file was replaced");
			}
			try (var children = Files.list(folder)) {
				if (children.count() != 1) throw new AssertionError("Left a partial file");
			}
			var backup = JsonFile.backup(file);
			JsonFile.write(file, new Gson(), Map.of("name", "New"));
			if (Files.mismatch(file, backup) < 0 || !Files.readString(backup).equals(original))
				throw new AssertionError("Incorrect backup");
			System.out.println("JsonFileCheck passed: replacement, rollback and backup");
		} finally {
			try (var files = Files.list(folder)) {
				for (var child : files.toList()) Files.delete(child);
			}
			Files.delete(folder);
		}
	}
}
