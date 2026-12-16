package com.mangavault.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import org.springframework.web.filter.OncePerRequestFilter;

/** Small shared CPU budget for standalone hosting behind a proxy, with no client-IP assumptions. */
final class LoginBudget extends OncePerRequestFilter {
  private final int limit;
  private final ArrayDeque<Long> recent = new ArrayDeque<>();

  LoginBudget(int limit) {
    this.limit = limit;
  }

  private synchronized boolean accept() {
    long now = System.nanoTime();
    while (!recent.isEmpty() && now - recent.getFirst() >= Duration.ofMinutes(1).toNanos())
      recent.removeFirst();
    if (recent.size() >= limit) return false;
    recent.addLast(now);
    return true;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
      FilterChain chain) throws IOException, ServletException {
    if ("POST".equals(request.getMethod()) && "/api/login".equals(request.getServletPath())
        && !accept()) {
      response.setHeader("Retry-After", "60");
      response.setStatus(429);
      return;
    }
    chain.doFilter(request, response);
  }
}
