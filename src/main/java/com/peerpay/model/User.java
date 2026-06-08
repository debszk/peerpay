package com.peerpay.model;

import jakarta.persistence.*;
import com.peerpay.exception.ValidationException;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User implements Serializable, HasId, Validatable {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true, length = 4)
    private String tag4;

    private String avatarPath;

    private String name;
    private String phone;
    private String ibanMasked;
    private String bank;

    @Column(nullable = false)
    private double reliabilityScore = 0.0;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_friends", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "friend_id", length = 36)
    private List<String> friendIds = new ArrayList<>();

    public User() {
        this.id = UUID.randomUUID().toString();
    }

    public User(String name, String phone, String ibanMasked, String bank) {
        this(); // setează id
        this.name = name;
        this.phone = phone;
        this.ibanMasked = ibanMasked;
        this.bank = bank;
    }

    // HasId
    @Override
    public String getId() {
        return id;
    }

    // identity
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getTag4() { return tag4; }
    public void setTag4(String tag4) { this.tag4 = tag4; }

    // personal
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getIbanMasked() { return ibanMasked; }
    public void setIbanMasked(String ibanMasked) { this.ibanMasked = ibanMasked; }

    public String getBank() { return bank; }
    public void setBank(String bank) { this.bank = bank; }

    public double getReliabilityScore() { return reliabilityScore; }
    public void bumpScore(double delta) { this.reliabilityScore += delta; }

    // friends
    public List<String> getFriendIds() { return friendIds; }
    public void addFriend(String userId) {
        if (!friendIds.contains(userId)) friendIds.add(userId);
    }

    public boolean isFriend(String userId) {
        return friendIds.contains(userId);
    }

    // avatar
    public String getAvatarPath() { return avatarPath; }
    public void setAvatarPath(String avatarPath) { this.avatarPath = avatarPath; }

    // validatable
    @Override
    public void validate() throws ValidationException {
        if (username == null || username.isBlank()) {
            throw new ValidationException("Username must not be blank.");
        }
        if (username.startsWith("#")) {
            throw new ValidationException("Username must not start with '#'.");
        }
        if (name == null || name.isBlank()) {
            throw new ValidationException("Full name must not be blank.");
        }
        if (phone == null || !phone.replaceAll("\\s+", "")
                .matches("^\\+\\d{8,15}$")) {
            throw new ValidationException("Phone must look like +4072xxxxxxx.");
        }
        if (bank == null || bank.isBlank()) {
            throw new ValidationException("Bank must be selected.");
        }
        if (ibanMasked == null ||
                !ibanMasked.replaceAll("\\s+", "")
                        .matches("^[A-Z]{2}[A-Z0-9*]{6,}$")) {
            throw new ValidationException("Masked IBAN is invalid.");
        }
    }
}
