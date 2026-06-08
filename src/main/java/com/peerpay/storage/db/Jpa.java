package com.peerpay.storage.db;

import com.peerpay.util.Config;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

public final class Jpa {

    private static EntityManagerFactory emf;

    private Jpa() {}

    public static void init(Config cfg) {
        if (emf != null) return;

        Map<String, Object> props = new HashMap<>();
        props.put("jakarta.persistence.jdbc.url", cfg.dbUrl);
        props.put("jakarta.persistence.jdbc.user", cfg.dbUser);
        props.put("jakarta.persistence.jdbc.password", cfg.dbPass);
        props.put("hibernate.dialect", cfg.dbDialect);
        props.put("hibernate.hbm2ddl.auto", cfg.dbDdl);
        props.put("hibernate.show_sql", String.valueOf(cfg.dbShowSql));

        emf = Persistence.createEntityManagerFactory("peerpayPU", props);
    }

    public static EntityManager em() {
        if (emf == null) {
            throw new IllegalStateException("Jpa.init(cfg) nu a fost apelat!");
        }
        return emf.createEntityManager();
    }

    public static Connection jdbc(Config cfg) throws SQLException {
        return DriverManager.getConnection(
                cfg.dbUrl,
                cfg.dbUser,
                cfg.dbPass
        );
    }

    public static void shutdown() {
        if (emf != null) {
            emf.close();
            emf = null;
        }
    }
}
