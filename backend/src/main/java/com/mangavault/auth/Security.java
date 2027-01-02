package com.mangavault.auth;

import java.security.Principal;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@Configuration
class Security {
  @Bean
  BCryptPasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  ApplicationRunner bootstrap(
      Accounts accounts,
      BCryptPasswordEncoder encoder,
      @Value("${vault.password}") String password) {
    return args -> {
      if (accounts.count() == 0) {
        if (password.length() < 14
            || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
          throw new IllegalStateException(
              "Set ADMIN_PASSWORD to 14–72 bytes, minimum 14 characters");
        accounts.save(new Account(encoder.encode(password)));
      }
    };
  }

  @Bean
  UserDetailsService users(Accounts accounts) {
    return name -> {
      String login = name.strip().toLowerCase(java.util.Locale.ROOT);
      java.util.Optional<Account> match;
      try {
        match = login.contains("@") ? accounts.findByVerifiedEmail(Access.address(login))
            : accounts.findByUsername(login);
      } catch (IllegalArgumentException malformed) {
        throw new UsernameNotFoundException("Invalid login");
      }
      Account a = match
              .orElseThrow(() -> new UsernameNotFoundException("Invalid login"));
      return new ReaderIdentity(a);
    };
  }

  @Bean
  SecurityFilterChain chain(
      HttpSecurity http, Accounts accounts,
      @Value("${server.servlet.session.cookie.secure:false}") boolean secure,
      org.springframework.jdbc.core.JdbcTemplate db,
      @Value("${VAULT_LOGIN_LIMIT:0}") int limit,
      com.mangavault.common.WorkWindow window)
      throws Exception {
    var device=new TrustedDevice(db,accounts,secure);
    http.addFilterBefore(device,org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class);
    if (limit < 0) throw new IllegalArgumentException("VAULT_LOGIN_LIMIT must be zero or a positive integer.");
    if (limit > 0)
      http.addFilterBefore(new LoginBudget(limit),
          org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
    return http.addFilterBefore(
            ReaderIdentity.verify(db, window),
            org.springframework.security.web.access.intercept.AuthorizationFilter.class)
        .csrf(csrf -> csrf.ignoringRequestMatchers("/api/telegram/webhook"))
        .authorizeHttpRequests(
            a ->
                a.requestMatchers(
                        "/",
                        "/index.html", "/robots.txt",
                        "/assets/**",
                        "/google0ba1f8e18047e69f.html","/icon.png","/glyph.svg","/about.html","/privacy.html","/terms.html","/info.css",
                        "/dusk.webp","/lily.svg","/api/background/login/desktop","/api/background/login/mobile",
                        "/library",
                        "/title/*",
                        "/chapters",
                        "/imports",
                        "/favorites",
                        "/collections",
                        "/genres",
                        "/explore",
                        "/discover/*",
                        "/bookmarks",
                        "/picks",
                        "/analytics",
                        "/admin",
                        "/review",
                        "/history",
                        "/backup",
                        "/updates",
                        "/profile",
                        "/settings")
                    .permitAll()
                    .requestMatchers("/api/access/options","/api/access/request","/api/access/complete","/api/telegram/webhook", "/api/session", "/api/login", "/actuator/health", "/error")
                    .permitAll()
                    .requestMatchers("/api/discover/chart-sources").hasAnyRole("ADMIN","MODERATOR")
                    .requestMatchers(
                        "/api/admin/**",
                        "/api/catalogue/dump",
                        "/api/restore",
                        "/api/enrich",
                        "/v3/**",
                        "/swagger-ui/**")
                    .hasRole("ADMIN")
                    .anyRequest()
                    .authenticated())
        .formLogin(
            f ->
                f.loginProcessingUrl("/api/login")
                    .successHandler(
                        (q, r, a) -> {
                          // Do not revive a login if another login or moderation won the race.
                          if (!(a.getPrincipal() instanceof ReaderIdentity who)
                              || db.update("update accounts set last_login=now(), session_version=session_version+1 "
                                      + "where id=? and session_version=? and banned=false",
                                  who.id, who.version) != 1) {
                            q.getSession().invalidate();
                            org.springframework.security.core.context.SecurityContextHolder.clearContext();
                            r.setStatus(401);
                            return;
                          }
                          who.version++;
                          device.login(q,r,who);
                          r.setStatus(204);
                        })
                    .failureHandler((q, r, e) -> r.setStatus(401)))
        .logout(l -> l.logoutUrl("/api/logout").addLogoutHandler((q,r,a)->device.forget(q,r)).logoutSuccessHandler((q, r, a) -> r.setStatus(204)))
        .exceptionHandling(e -> e.authenticationEntryPoint((q, r, x) -> r.setStatus(401)))
        .requestCache(c -> c.disable())
        .build();
  }
}

@RestController
@lombok.RequiredArgsConstructor
class SessionApi {
  private final ProfileMapper mapper;
  private final Accounts accounts;

  @GetMapping("/api/profile")
  ProfileMapper.Profile profile(Principal user) {
    return mapper.view(accounts.findByUsername(user.getName()).orElseThrow());
  }

  @GetMapping("/api/session")
  Map<String, Object> session(CsrfToken token, Principal user, jakarta.servlet.http.HttpSession session) {
    if(user!=null){
      synchronized(session){
        if(session.getAttribute("conversation")==null)session.setAttribute("conversation",java.util.UUID.randomUUID().toString());
        return Map.of("csrf",token.getToken(),"authenticated",true,"conversation",session.getAttribute("conversation"));
      }
    }
    return Map.of("csrf", token.getToken(), "authenticated", user != null);
  }
}
