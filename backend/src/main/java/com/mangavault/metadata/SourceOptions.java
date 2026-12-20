package com.mangavault.metadata;

import com.mangavault.auth.Owner;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class SourceOptions {
  final JdbcTemplate db;
  final Owner owner;
  final MangaBaka mb;
  final Kitsu kitsu;
  final ReleaseClient mu;
  final TransactionTemplate tx;
  record Options(boolean combine, boolean kitsu) {}
  @GetMapping("/api/admin/catalogue-options")
  Options settings(){
    return db.queryForObject("select combine_mu,kitsu from catalogue_options where id=1",
        (r,i)->new Options(r.getBoolean(1),r.getBoolean(2)));
  }
  @PostMapping("/api/admin/catalogue-options")
  Options change(@RequestBody Options request){
    var previous=settings();
    if(request.kitsu()&&!previous.kitsu()){
      if(!mb.enabled()||!MangaBaka.allowed("KITSU"))throw new IllegalArgumentException("Online access disabled.");
      try{
        if(kitsu.search("One Piece").isEmpty())throw new IllegalStateException();
      }catch(RuntimeException offline){throw new IllegalArgumentException("Kitsu did not pass the search test. Settings unchanged.");}
    }
    tx.executeWithoutResult(s->{
      if(db.update("update catalogue_options set combine_mu=?,kitsu=? where id=1 and combine_mu=? and kitsu=?",
          request.combine,request.kitsu,previous.combine,previous.kitsu)!=1)
        throw new IllegalArgumentException("Reload the source settings.");
      db.update("insert into moderation_log(actor,action,subject) values(?,'Catalogue sources',?)",
          owner.id(),"Combined search "+request.combine+" · Kitsu "+request.kitsu);
    });
    return settings();
  }

  @GetMapping("/api/editions/{uid}")
  Object edition(@PathVariable UUID uid){
    var edition=db.queryForMap("""
        select c.* from catalogue c where edition_uid=? or id=(
          select manga from edition_redirects where old_uid=?)
        """,uid.toString(),uid.toString());
    edition.put("sources",EditionSources.keys(db,((Number)edition.get("id")).longValue()));
    return edition;
  }

  // Secondary results stay separate unless a provider explicitly cross-references the same format.
  List<MetadataProvider.Comic> supplement(String q,List<MetadataProvider.Comic> primary){
    return supplement(q,primary,new HashMap<>());
  }

  List<MetadataProvider.Comic> supplement(String q,List<MetadataProvider.Comic> primary,Map<Long,String> providers){
    for(var c:primary) providers.put(c.id(),"MangaBaka");
    var options=settings();
    List<MetadataProvider.Comic> all=new ArrayList<>(primary);
    if(!q.isBlank()&&(options.combine||primary.isEmpty())&&MangaBaka.allowed("MU")){
      try{
        for(var c:mu.find(q))
          if(primary.stream().noneMatch(p->Objects.equals(p.muId(),c.muId())&&p.format().equals(c.format()))){
            all.add(c);
            providers.put(c.id(),"MangaUpdates");
          }
      }catch(RuntimeException ignored){}
    }
    if(options.kitsu&&!q.isBlank())try{
      for(var c:kitsu.search(q)){
        all.add(c);
        providers.put(c.id(),"Kitsu");
      }
    }catch(RuntimeException ignored){}
    return all;
  }
}
