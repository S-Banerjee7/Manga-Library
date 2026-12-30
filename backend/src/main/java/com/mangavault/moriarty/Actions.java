package com.mangavault.moriarty;

import com.mangavault.auth.Owner;
import com.mangavault.library.*;
import com.mangavault.metadata.MatchAssist;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/moriarty")
@RequiredArgsConstructor
class Actions {
  final Governance policy;
  final Owner owner;
  final JdbcTemplate db;
  final Library library;
  final Matches matches;
  final MatchAssist assist;
  final Shelves shelves;

  @Transactional
  @PostMapping("/matches")
  public MatchAssist.Receipt approveMatches(@RequestBody MatchAssist.Batch batch){
    policy.state(owner.id(),true).reviewing();
    return assist.link(batch,true);
  }

  record Selection(long id,long revision){}
  record ShelfApproval(String shelf,List<Selection> entries){}
  @Transactional
  @PostMapping("/collection")
  public MatchAssist.Receipt approveShelf(@RequestBody ShelfApproval request){
    long id=owner.id();
    var s=policy.state(id,true);
    s.require(s.personal() && s.guide());
    var entries=request.entries;
    if(entries==null || entries.isEmpty() || entries.size()>12 || entries.stream().anyMatch(Objects::isNull)
        || request.shelf==null || request.shelf.isBlank())throw new IllegalArgumentException("Review the selection.");
    String shelf=request.shelf.strip();
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    for(var e:entries.stream().sorted(Comparator.comparingLong(Selection::id)).toList()){
      var row=library.lock(id,e.id,e.revision);
      if(Shelves.names(row.get("shelves")).contains(shelf))throw new IllegalStateException();
    }
    shelves.write(new Shelves.Change("add",shelf,null,entries.stream().map(Selection::id).toList()));
    UUID batch=UUID.randomUUID();
    for(var e:entries) db.update("""
        insert into moriarty_actions(batch,owner,entry_id,after_revision,shelf) values(?,?,?,?,?)
        """,batch.toString(),id,e.id,e.revision+1,shelf);
    return new MatchAssist.Receipt(batch);
  }

  @GetMapping("/history")
  Object actionHistory(){
    return db.queryForList("""
        select a.id,a.batch,a.entry_id,e.title,a.shelf,a.target,c.title linked,a.approved,a.undone,
          if(a.undone is null and e.revision=a.after_revision
             and (a.target is null or (e.manga=a.target and p.after_revision=e.revision)),1,0) eligible
        from moriarty_actions a join entries e on e.id=a.entry_id and e.owner=a.owner
        left join catalogue c on c.id=a.target left join prior_matches p on p.entry_id=e.id
        where a.owner=? order by a.id desc limit 120
        """,owner.id());
  }

  record Reversal(UUID batch,List<Long> actions){}
  @Transactional
  @PostMapping("/undo")
  public void reverseActions(@RequestBody Reversal choice){
    long id=owner.id();
    if(choice.batch==null || choice.actions==null || choice.actions.size()>12)
      throw new IllegalArgumentException("Review the batch.");
    db.queryForObject("select id from accounts where id=? for update",Long.class,id);
    var rows=db.queryForList("""
        select * from moriarty_actions where owner=? and batch=? and undone is null order by entry_id for update
        """,id,choice.batch.toString()).stream()
        .filter(r->choice.actions.isEmpty() || choice.actions.contains((Long)r.get("id"))).toList();
    if(rows.isEmpty() || !choice.actions.isEmpty() && choice.actions.size()!=rows.size())throw new IllegalStateException();
    for(var r:rows){
      long entry=(Long)r.get("entry_id"),rev=(Long)r.get("after_revision");
      var current=library.lock(id,entry,rev);
      if(r.get("target")!=null){
        if(!r.get("target").equals(current.get("manga")))throw new IllegalStateException();
        matches.decide(entry,new Matches.Decision(rev,"undo",null,null));
      }else{
        String name=(String)r.get("shelf");
        if(!Shelves.names(current.get("shelves")).contains(name))throw new IllegalStateException();
        shelves.write(new Shelves.Change("remove",name,null,List.of(entry)));
      }
      db.update("update moriarty_actions set undone=utc_timestamp(6) where id=?",r.get("id"));
    }
  }
}
