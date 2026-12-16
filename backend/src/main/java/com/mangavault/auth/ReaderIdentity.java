package com.mangavault.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.web.filter.OncePerRequestFilter;

// Bind sessions to immutable account IDs even when an old username is reused.
final class ReaderIdentity extends User {
  final long id;
  volatile long version;

  ReaderIdentity(Account a) {
    super(
        a.username,
        a.passwordHash,
        !a.banned,
        true,
        true,
        true,
        List.of(new SimpleGrantedAuthority("ROLE_" + a.role)));
    id = a.id;
    version = a.sessionVersion;
  }

  static OncePerRequestFilter verify(JdbcTemplate db, com.mangavault.common.WorkWindow window) {
    return new OncePerRequestFilter() {
      @Override
      protected void doFilterInternal(
          HttpServletRequest req, HttpServletResponse res, FilterChain next)
          throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null
            && auth.getPrincipal() instanceof ReaderIdentity who
            && req.getServletPath().startsWith("/api/")
            && !db.queryForObject(
                "select exists(select 1 from accounts where id=? and session_version=? and"
                    + " banned=false)",
                Boolean.class,
                who.id,
                who.version)) {
          var session = req.getSession(false);
          if (session != null) session.invalidate();
          SecurityContextHolder.clearContext();
          if (!req.getServletPath().equals("/api/session")) {
            res.setStatus(401);
            return;
          }
        }
        if (SecurityContextHolder.getContext().getAuthentication() != null
            && auth.getPrincipal() instanceof ReaderIdentity
            && req.getServletPath().startsWith("/api/")) window.active();
        next.doFilter(req, res);
      }
    };
  }
}
