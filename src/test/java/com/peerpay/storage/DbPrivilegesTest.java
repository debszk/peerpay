package com.peerpay.storage;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertThrows;

public class DbPrivilegesTest {

    private static final String URL =
            "jdbc:mysql://localhost:3306/peerpay";

    private static final String ADMIN_USER = "peerpay_admin";
    private static final String ADMIN_PASS = "admin_pass";

    private static final String APP_USER = "peerpay_app";
    private static final String APP_PASS = "app_pass";

    @Test
    void admin_can_create_table() throws Exception {
        try (Connection c = DriverManager.getConnection(URL, ADMIN_USER, ADMIN_PASS);
             Statement st = c.createStatement()) {

            st.executeUpdate("CREATE TABLE IF NOT EXISTS __priv_test (id INT)");
            st.executeUpdate("DROP TABLE __priv_test");
        }
    }

    @Test
    void app_user_cannot_create_table() throws Exception {
        try (Connection c = DriverManager.getConnection(URL, APP_USER, APP_PASS);
             Statement st = c.createStatement()) {

            assertThrows(SQLException.class, () ->
                    st.executeUpdate("CREATE TABLE __priv_test_fail (id INT)")
            );
        }
    }
}
