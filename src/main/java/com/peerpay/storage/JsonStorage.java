package com.peerpay.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.peerpay.exception.StorageException;
import com.peerpay.model.DataSnapshot;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

public class JsonStorage {
    private final Gson gson;

    public JsonStorage() {
        gson = new GsonBuilder()
                .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
                .setPrettyPrinting()
                .create();
    }

    public void save(DataSnapshot snapshot, Path file) throws StorageException {
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                gson.toJson(snapshot, w);
            }
        } catch (IOException e) {
            throw new StorageException("Failed to save JSON data to " + file, e);
        }
    }

    public DataSnapshot load(Path file) throws StorageException {
        try (Reader r = Files.newBufferedReader(file)) {
            return gson.fromJson(r, DataSnapshot.class);
        } catch (IOException e) {
            throw new StorageException("Failed to read JSON data from " + file, e);
        }
    }
}
