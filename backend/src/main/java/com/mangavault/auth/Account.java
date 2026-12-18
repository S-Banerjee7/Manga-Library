package com.mangavault.auth;

import jakarta.persistence.*;
import java.util.Optional;
import lombok.*;
import org.springframework.data.jpa.repository.JpaRepository;

@Entity
@Table(name = "accounts")
@Getter
@NoArgsConstructor
public class Account {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  Long id;

  String username, passwordHash, role, verifiedEmail;
  boolean banned;
  long sessionVersion;

  public String getUsername() {
    return username;
  }

  public String getRole() {
    return role;
  }

  Account(String hash) {
    username = "admin";
    passwordHash = hash;
    role = "ADMIN";
  }
}

interface Accounts extends JpaRepository<Account, Long> {
  Optional<Account> findByVerifiedEmail(String email);
  Optional<Account> findByUsername(String name);
}
