package com.mangavault.auth;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class Owner {
  private final Accounts accounts;

  public long id() {
    var principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    if (principal instanceof ReaderIdentity reader) return reader.id;
    return accounts
        .findByUsername(SecurityContextHolder.getContext().getAuthentication().getName())
        .orElseThrow()
        .id;
  }
}
