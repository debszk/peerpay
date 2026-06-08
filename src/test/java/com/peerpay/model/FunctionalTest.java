package com.peerpay.model;

import com.peerpay.model.enums.ObligationStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

public class FunctionalTest {

    @Test
    void user_username_isStored() {
        User u = new User();
        u.setUsername("deb");
        assertEquals("deb", u.getUsername());
    }

    @Test
    void user_id_isGenerated() {
        User u = new User();
        assertNotNull(u.getId());
        assertFalse(u.getId().isBlank());
    }

    @Test
    void obligation_status_canChange() {
        Obligation o = new Obligation();
        o.setStatus(ObligationStatus.PAID);
        assertEquals(ObligationStatus.PAID, o.getStatus());
    }

    @Test
    void obligation_amount_isStoredCorrectly() {
        Obligation o = new Obligation();
        o.setAmount(new BigDecimal("99.99"));
        assertEquals(new BigDecimal("99.99"), o.getAmount());
    }
}