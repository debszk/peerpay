package com.peerpay.storage;

import com.peerpay.exception.StorageException;
import com.peerpay.model.DataSnapshot;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;

public class ObjectStreamStorage {

    public void save(DataSnapshot snapshot, Path file) throws StorageException {
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream os = Files.newOutputStream(file);
                 ObjectOutputStream out = new ObjectOutputStream(os)) {
                out.writeObject(snapshot);
            }
        } catch (IOException e) {
            throw new StorageException("Failed to save binary data to " + file, e);
        }
    }

    public DataSnapshot load(Path file) throws StorageException, ClassNotFoundException {
        try (InputStream is = Files.newInputStream(file);
             ObjectInputStream in = new ObjectInputStream(is)) {
            return (DataSnapshot) in.readObject();
        } catch (IOException e) {
            throw new StorageException("Failed to read binary data from " + file, e);
        }
    }
}
