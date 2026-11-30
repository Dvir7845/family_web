package com.familyhome.member;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import org.hibernate.Hibernate;
import org.hibernate.annotations.NaturalId;

@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NaturalId
    @Column(nullable = false, unique = true)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.MEMBER;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean driver;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean taskManager;

    public boolean isDriver() {
        return driver;
    }

    public void changeDriver(boolean driver) {
        this.driver = driver;
    }

    public boolean isTaskManager() {
        return taskManager;
    }

    public void changeTaskManager(boolean taskManager) {
        this.taskManager = taskManager;
    }

    protected AppUser() {}

    public AppUser(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void changeRole(Role role) {
        this.role = role;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || Hibernate.getClass(this) != Hibernate.getClass(obj)) {
            return false;
        }
        AppUser other = (AppUser) obj;
        return username != null && Objects.equals(username, other.getUsername());
    }

    @Override
    public int hashCode() {
        return Objects.hash(username);
    }
}
