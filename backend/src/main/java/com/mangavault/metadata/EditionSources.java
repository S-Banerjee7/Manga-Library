package com.mangavault.metadata;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Numeric IDs remain route-compatible. Only recorded provider keys drive refresh. */
public final class EditionSources {
  private EditionSources(){}
  public static void record(JdbcTemplate db,long id) {
    db.update("""
        insert into edition_sources(manga,provider,remote_key)
        select c.id,k.p,case when k.p='mu' then coalesce(nullif(c.mu_id,''),lower(conv(-c.id,10,36)))
           else cast(if(c.id>=?,c.id-?,c.id) as char) end
        from catalogue c join (select 'mb' p union all select 'kitsu' union all select 'mu') k
          on (k.p=if(c.id>=?,'kitsu','mb') and c.id>0)
             or (k.p='mu' and (c.id<0 or nullif(c.mu_id,'') is not null))
        where c.id=?
        on duplicate key update remote_key=edition_sources.remote_key
        """,Kitsu.BASE,Kitsu.BASE,Kitsu.BASE,id);
  }

  static Map<Long,String> labels(JdbcTemplate db,Collection<?> ids) {
    Map<Long,String> labels=new HashMap<>();
    if(ids.isEmpty()) return labels;
    // Prefer the primary edition provider over a secondary release mapping.
    db.query("select manga,provider from edition_sources where manga in ("+
        String.join(",",Collections.nCopies(ids.size(),"?"))+") order by provider='mu',provider",
        rs->{
          String name=switch(rs.getString(2)){
            case "mb" -> "MangaBaka";
            case "mu" -> "MangaUpdates";
            case "kitsu" -> "Kitsu";
            default -> null;
          };
          if(name!=null) labels.putIfAbsent(rs.getLong(1),name);
        },ids.toArray());
    return labels;
  }

  static Map<String,String> keys(JdbcTemplate db,long id){
    Map<String,String> keys=new HashMap<>();
    db.query("select provider,remote_key from edition_sources where manga=?",
        rs->{keys.put(rs.getString(1),rs.getString(2));},id);
    return keys;
  }
}
