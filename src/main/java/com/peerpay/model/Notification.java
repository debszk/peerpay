package com.peerpay.model;

import com.peerpay.model.enums.NotificationType;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.UUID;

public class Notification implements Serializable, HasId {
    private static final long serialVersionUID = 1L;

    private final String id = UUID.randomUUID().toString();
    private String userId;                 // who should see it
    private String message;
    private NotificationType type;
    private LocalDateTime createdAt = LocalDateTime.now();
    private boolean read;

    public Notification() {}

    public Notification(String userId, String message, NotificationType type) {
        this.userId = userId;
        this.message = message;
        this.type = type;
    }

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public NotificationType getType() { return type; }
    public void setType(NotificationType type) { this.type = type; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
}
