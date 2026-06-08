package com.peerpay;

import com.peerpay.model.*;
import com.peerpay.model.enums.*;
import com.peerpay.storage.*;
import com.peerpay.util.Config;
import com.peerpay.util.ConfigLoader;

import java.math.BigDecimal;
import java.nio.file.*;
import java.time.LocalDateTime;

import com.peerpay.exception.StorageException;

import com.peerpay.storage.db.Jpa;

import com.peerpay.storage.db.DbSmokeTest;

import java.io.IOException;

public class Main {


    public static void main(String[] args) {
        System.out.println("PeerPay boot OK");

        Config cfg;
        try {
            cfg = ConfigLoader.loadFromClasspath("application.properties");
        } catch (IOException | IllegalArgumentException e) {
            cfg = new Config();
            System.out.println("Config problem (" + e.getMessage() +
                    "), using default data dir: " + cfg.dataDir);
        }
        Jpa.init(cfg);

        try {
            Path dir = Path.of(cfg.dataDir);
            Files.createDirectories(dir);

            DataSnapshot s = new DataSnapshot();

            User ana  = new User("Ana Pop", "+40721111222", "ROxx **** **** 1234", "BT");
            User vlad = new User("Vlad Ionescu", "+40723334455", "ROxx **** **** 9876", "ING");
            ana.addFriend(vlad.getId());
            vlad.addFriend(ana.getId());
            s.users.add(ana);
            s.users.add(vlad);

            Obligation o1 = new Obligation(vlad.getId(), ana.getId(),
                    new BigDecimal("27.50"), "Pizza split", LocalDateTime.now().plusDays(1));
            o1.setStatus(ObligationStatus.ACTIVE);
            s.obligations.add(o1);

            s.notifications.add(new Notification(ana.getId(),
                    "Vlad owes you 27.50 for Pizza", NotificationType.PAYMENT_PENDING_CONFIRMATION));

            JsonStorage js = new JsonStorage();
            Path jsonFile = dir.resolve("peerpay.json");
            long t1 = System.nanoTime();
            js.save(s, jsonFile);
            DataSnapshot sFromJson = js.load(jsonFile);
            long t2 = System.nanoTime();
            System.out.printf("JSON   size = %d bytes, save+load = %d µs%n",
                    Files.size(jsonFile), (t2 - t1) / 1000);

            ObjectStreamStorage os = new ObjectStreamStorage();
            Path binFile = dir.resolve("peerpay.bin");
            t1 = System.nanoTime();
            os.save(s, binFile);
            DataSnapshot sFromBin = os.load(binFile);
            t2 = System.nanoTime();
            System.out.printf("Object size = %d bytes, save+load = %d µs%n",
                    Files.size(binFile), (t2 - t1) / 1000);

            if ("json".equalsIgnoreCase(cfg.storageFormat)) {
                System.out.println("Active format: JSON → " + jsonFile.toAbsolutePath());
                System.out.println("From JSON first user: " + sFromJson.users.get(0).getName());
            } else {
                System.out.println("Active format: BIN  → " + binFile.toAbsolutePath());
                System.out.println("From BIN first user: " + sFromBin.users.get(0).getName());
            }

        } catch (IOException e) {
            System.err.println("I/O error while saving/loading data: " + e.getMessage());
            e.printStackTrace();
        } catch (ClassNotFoundException e) {
            System.err.println("Binary data is incompatible with current classes: " + e.getMessage());
            e.printStackTrace();
        } catch (StorageException e) {
            System.err.println("Storage error: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            System.err.println("Unexpected fatal error: " + e);
            e.printStackTrace();
        }

    }
}
