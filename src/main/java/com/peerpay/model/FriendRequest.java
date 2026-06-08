package com.peerpay.model;

import com.peerpay.model.enums.FriendRequestStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "friend_requests")
public class FriendRequest {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 36)
    private String fromUserId;

    @Column(nullable = false, length = 36)
    private String toUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FriendRequestStatus status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public FriendRequest() {
        this.id = UUID.randomUUID().toString();
        this.createdAt = LocalDateTime.now();
        this.status = FriendRequestStatus.PENDING;
    }

    public FriendRequest(String fromUserId, String toUserId) {
        this();
        this.fromUserId = fromUserId;
        this.toUserId = toUserId;
    }

    public String getId() { return id; }
    public String getFromUserId() { return fromUserId; }
    public String getToUserId() { return toUserId; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public FriendRequestStatus getStatus() { return status; }
    public void setStatus(FriendRequestStatus status) { this.status = status; }
}