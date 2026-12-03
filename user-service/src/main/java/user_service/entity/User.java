package user_service.entity;

import jakarta.persistence.*;

import java.time.OffsetDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "email_verified_at")
    private OffsetDateTime emailVerifiedAt;

    public enum Role {
        USER,
        ADMIN
    }

    public User() {
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public OffsetDateTime getEmailVerifiedAt() {
    return emailVerifiedAt;
    }

    public void setEmailVerifiedAt(
            OffsetDateTime emailVerifiedAt
    ) {
        this.emailVerifiedAt = emailVerifiedAt;
    }

    @Column(name = "username_changed_at")
    private OffsetDateTime usernameChangedAt;

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public OffsetDateTime getUsernameChangedAt() {
        return usernameChangedAt;
    }

    public void setUsernameChangedAt(
            OffsetDateTime usernameChangedAt
    ) {
        this.usernameChangedAt = usernameChangedAt;
    }
}