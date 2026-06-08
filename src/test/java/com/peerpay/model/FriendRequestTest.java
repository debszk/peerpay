package com.peerpay.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class FriendRequestTest {

    @Test
    void ctor_noArgs_createsFriendRequest() {
        FriendRequest fr = new FriendRequest();
        assertNotNull(fr);
        assertNotNull(fr.getId());
    }

    @Test
    void ctor_params_setsUsersAndPendingStatus() {
        FriendRequest fr = new FriendRequest("u1", "u2");

        assertNotNull(fr.getId());
        assertEquals("u1", fr.getFromUserId());
        assertEquals("u2", fr.getToUserId());
        assertNotNull(fr.getCreatedAt());
        assertEquals(com.peerpay.model.enums.FriendRequestStatus.PENDING, fr.getStatus());
    }

}
