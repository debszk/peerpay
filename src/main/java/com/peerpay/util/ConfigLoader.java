package com.peerpay.util;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class ConfigLoader {

    public static Config loadFromClasspath(String resourceName) throws IOException {
        InputStream in = Thread.currentThread()
                .getContextClassLoader()
                .getResourceAsStream(resourceName);

        if (in == null) {

            throw new FileNotFoundException("Missing resource: " + resourceName);
        }

        try (in) {
            Properties p = new Properties();

            p.load(in);

            System.out.println("=== CONFIG LOADED from classpath: " + resourceName + " ===");
            System.out.println("db.url  = " + p.getProperty("db.url"));
            System.out.println("db.user = " + p.getProperty("db.user"));
            System.out.println("db.pass = " + p.getProperty("db.pass"));
            System.out.println("==========================================================");

            Config c = new Config();

            c.storageFormat = p.getProperty("storage.format", c.storageFormat);
            c.dataDir       = p.getProperty("data.dir", c.dataDir);

            String sampleUsersStr = p.getProperty("sample.users");
            if (sampleUsersStr != null) {
                try {
                    c.sampleUsers = Integer.parseInt(sampleUsersStr);
                } catch (NumberFormatException e) {
                    System.err.println(
                            "Invalid sample.users = '" + sampleUsersStr +
                                    "', using default " + c.sampleUsers
                    );
                }
            }

            c.dbUrl     = p.getProperty("db.url");
            c.dbUser    = p.getProperty("db.user");
            c.dbPass    = p.getProperty("db.pass");
            c.dbDialect = p.getProperty("db.dialect", "org.hibernate.dialect.MySQL8Dialect");
            c.dbDdl     = p.getProperty("db.ddl", "update");

            String showSqlStr = p.getProperty("db.showSql");
            if (showSqlStr != null) {
                c.dbShowSql = Boolean.parseBoolean(showSqlStr);
            }

            c.validate();

            return c;
        }
    }
}
