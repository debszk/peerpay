package com.peerpay.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.util.UUID;

@Entity
@Table(
        name = "accounts",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_accounts_username_tag", columnNames = {"username", "tag4"}),
                @UniqueConstraint(name = "uq_accounts_userid", columnNames = {"userId"})
        }
)
public class AccountEntity implements Serializable {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 64)
    private String username;

    @Column(nullable = false, length = 128)
    private String password;

    @Column(nullable = false, length = 16)
    private String role; // "ADMIN" / "USER"

    @Column(length = 36)
    private String userId; // null pentru ADMIN

    @Column(nullable = false, length = 4)
    private String tag4;   // "0001".."9999"

    public AccountEntity() {
        this.id = UUID.randomUUID().toString();
    }

    // --- getters/setters (IMPORTANT: astea îți lipseau, de aici erau erorile) ---
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getTag4() { return tag4; }
    public void setTag4(String tag4) { this.tag4 = tag4; }
}
