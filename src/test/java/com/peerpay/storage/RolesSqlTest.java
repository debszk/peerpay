package com.peerpay.storage;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class RolesSqlTest {

    @Test
    void rolesSqlIsPackaged() {
        assertNotNull(getClass().getResource("/roles.sql"),
                "roles.sql must exist in src/main/resources");
    }
}
