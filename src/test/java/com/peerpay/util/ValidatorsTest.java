package com.peerpay.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class ValidatorsTest {

    @Test
    void requireNotBlank_throwsOnNullOrBlank() {
        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireNotBlank(null, "x"));

        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireNotBlank("   ", "x"));

        assertDoesNotThrow(() -> Validators.requireNotBlank("ok", "x"));
    }

    @Test
    void requirePhone_acceptsValid_andRejectsInvalid() {
        assertDoesNotThrow(() -> Validators.requirePhone("+40721234567"));

        assertThrows(IllegalArgumentException.class,
                () -> Validators.requirePhone("0721234567"));

        assertThrows(IllegalArgumentException.class,
                () -> Validators.requirePhone("+40"));
    }

    @Test
    void requireAmount_rejectsNegativeAndTooManyDecimals() {
        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireAmount("-1"));

        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireAmount("0"));

        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireAmount("12.345"));

        assertDoesNotThrow(() -> Validators.requireAmount("12.50"));
        assertDoesNotThrow(() -> Validators.requireAmount("12"));
    }

    @Test
    void requireSqlSafe_blocksDropAndTruncate() {
        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireSqlSafe("DROP TABLE users"));

        assertThrows(IllegalArgumentException.class,
                () -> Validators.requireSqlSafe("  truncate table accounts  "));

        assertDoesNotThrow(() -> Validators.requireSqlSafe("SELECT * FROM users"));
        assertDoesNotThrow(() -> Validators.requireSqlSafe("UPDATE users SET x=1"));
    }
}
