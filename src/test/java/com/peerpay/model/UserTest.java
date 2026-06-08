package com.peerpay.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class UserTest {

    @Test
    void ctor_noArgs_createsUser() {
        User u = new User();
        assertNotNull(u);
        assertNotNull(u.getId());
        assertFalse(u.getId().isBlank());
    }

    @Test
    void username_isStoredCorrectly() {
        User u = new User();
        u.setUsername("deb");
        assertEquals("deb", u.getUsername());
    }

    @Test
    void ctor_params_setsPersonalFields() {
        User u = new User("Deborah", "+40721234567", "RO12****ABCD", "BT");

        assertNotNull(u.getId());
        assertEquals("Deborah", u.getName());
        assertEquals("+40721234567", u.getPhone());
        assertEquals("RO12****ABCD", u.getIbanMasked());
        assertEquals("BT", u.getBank());
    }

}