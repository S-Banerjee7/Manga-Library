package com.mangavault.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

// Only bootstrap a new session on the explicit session check. Normal requests still require CSRF.
@RequiredArgsConstructor
final class TrustedDevice extends OncePerRequestFilter {
  static final String NAME="glyph_device";
  final JdbcTemplate db;
  final Accounts accounts;
  final boolean secure;
  private void cookie(HttpServletResponse response,String value){
    Cookie c=new Cookie(NAME,value);
    c.setPath("/api"); c.setHttpOnly(true); c.setSecure(secure); c.setAttribute("SameSite","Strict");
    c.setMaxAge(value.isEmpty()?0:604800);
    response.addCookie(c);
  }
  private String read(HttpServletRequest q){
    if(q.getCookies()!=null)for(var c:q.getCookies())
      if(NAME.equals(c.getName())&&c.getValue().matches("[0-9a-f]{64}"))return Access.hash(c.getValue());
    return null;
  }
  void forget(HttpServletRequest q,HttpServletResponse r){
    String digest=read(q);
    if(digest!=null)db.update("delete from trusted_device where digest=?",digest);
    if(!"yes".equals(q.getParameter("remember"))||!"/api/login".equals(q.getServletPath()))cookie(r,"");
  }
  void login(HttpServletRequest q,HttpServletResponse r,ReaderIdentity who){
    forget(q,r);
    if(!"yes".equals(q.getParameter("remember")))return;
    String value=(UUID.randomUUID().toString()+UUID.randomUUID()).replace("-","");
    db.update("""
        insert into trusted_device(owner,digest,login_version,expires)
        values(?,?,?,timestampadd(day,7,utc_timestamp()))
        on duplicate key update digest=values(digest),login_version=values(login_version),expires=values(expires)
        """,who.id,Access.hash(value),who.version);
    cookie(r,value);
  }
  @Override protected void doFilterInternal(HttpServletRequest q,HttpServletResponse r,FilterChain chain)
      throws ServletException,IOException {
    if("/api/session".equals(q.getServletPath()) && "GET".equals(q.getMethod())
        && SecurityContextHolder.getContext().getAuthentication()==null){
      String digest=read(q);
      if(digest!=null){
        var rows=db.queryForList("select owner,login_version from trusted_device where digest=? and expires>utc_timestamp()",digest);
        if(!rows.isEmpty()){
          var row=rows.getFirst();
          var account=accounts.findById(((Number)row.get("owner")).longValue()).orElse(null);
          if(account!=null&&!account.banned&&account.sessionVersion==((Number)row.get("login_version")).longValue()){
            var who=new ReaderIdentity(account);
            who.eraseCredentials();
            if(q.getSession(false)!=null)q.changeSessionId();
            var context=SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(who,null,who.getAuthorities()));
            SecurityContextHolder.setContext(context);
            new HttpSessionSecurityContextRepository().saveContext(context,q,r);
          }
        }
      }
    }
    chain.doFilter(q,r);
  }
}
