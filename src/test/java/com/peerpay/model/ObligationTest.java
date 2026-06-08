package com.peerpay.model;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

public class ObligationTest {

    @Test
    void ctor_noArgs_createsObligationWithId() {
        Obligation o = new Obligation();
        assertNotNull(o);
        assertNotNull(o.getId());
        assertFalse(o.getId().isBlank());
    }

    @Test
    void setters_setFieldsCorrectly() {
        Obligation o = new Obligation();

        o.setFromUserId("from");
        o.setToUserId("to");
        o.setAmount(new BigDecimal("10.50"));
        o.setDescription("test");

        assertEquals("from", o.getFromUserId());
        assertEquals("to", o.getToUserId());
        assertEquals(new BigDecimal("10.50"), o.getAmount());
        assertEquals("test", o.getDescription());
    }

    @Test
    void ctor_params_setsFieldsAndPendingStatus() {
        var due = java.time.LocalDateTime.of(2026, 1, 1, 12, 0);
        Obligation o = new Obligation(
                "fromUser",
                "toUser",
                new BigDecimal("10.50"),
                "desc",
                due
        );

        assertNotNull(o.getId());
        assertEquals("fromUser", o.getFromUserId());
        assertEquals("toUser", o.getToUserId());
        assertEquals(new BigDecimal("10.50"), o.getAmount());
        assertEquals("desc", o.getDescription());
        assertEquals(due, o.getDueAt());
        assertEquals(com.peerpay.model.enums.ObligationStatus.PENDING, o.getStatus());
    }

}
