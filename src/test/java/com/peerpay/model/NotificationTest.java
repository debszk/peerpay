package com.peerpay.model;

import com.peerpay.model.enums.NotificationType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class NotificationTest {

    @Test
    void ctor_noArgs_createsNotification() {
        Notification n = new Notification();
        assertNotNull(n);
        assertNotNull(n.getId());
    }

    @Test
    void ctor_params_setsFields() {
        Notification n = new Notification(
                "u1",
                "hello",
                NotificationType.FRIEND_REQUEST
        );

        assertNotNull(n.getId());
        assertEquals("u1", n.getUserId());
        assertEquals("hello", n.getMessage());
        assertEquals(NotificationType.FRIEND_REQUEST, n.getType());
        assertNotNull(n.getCreatedAt());
    }
}
