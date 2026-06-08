package com.peerpay.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class AccountEntityTest {

    @Test
    void ctor_noArgs_createsAccount() {
        AccountEntity a = new AccountEntity();
        assertNotNull(a);
        assertNotNull(a.getId());
    }
}
