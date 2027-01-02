package com.mangavault.library;

import com.mangavault.auth.Owner;
import com.mangavault.metadata.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/library/{id}/match")
public class Matches {
  final Owner owner;
  final Library library;
  final Releases releases;
  final Catalogue catalogue;
  final JdbcTemplate db;

  public record Decision(long revision, String action, Long manga, String format) {}

  public static String format(String value) {
    if (value == null || value.isBlank()) return null;
    if (!Set.of("novel", "manga", "manhwa", "manhua", "oel", "other").contains(value))
      throw new IllegalArgumentException("Choose an available format.");
    return value;
  }

  @PutMapping
  @Transactional
  public void decide(@PathVariable long id, @RequestBody Decision choice) {
    long account = owner.id();
    var old = library.lock(account, id, choice.revision);
    if ("undo".equals(choice.action)) {
      int changed =
          db.update(
              """
              update entries e join prior_matches p on e.id=p.entry_id and e.revision=p.after_revision
              set e.manga=p.manga,e.edition=p.edition,e.sync_state=p.sync_state,e.source_url=p.source_url,
              e.feed_override=p.feed_override,e.external_cover=p.external_cover,e.revision=e.revision+1,e.modified=now(6)
              where e.owner=? and e.id=?
              """,
              account,
              id);
      if (changed != 1) throw new IllegalStateException();
      db.update("delete from prior_matches where entry_id=?", id);
    } else {
      db.update("delete from prior_matches where entry_id=?", id);
      db.update(
          """
          insert into prior_matches(entry_id,after_revision,manga,edition,sync_state,feed_override,source_url,external_cover)
          select id,revision+1,manga,edition,if(sync_state in ('queued','retry'),'review',sync_state),feed_override,source_url,external_cover from entries where id=?
          """,
          id);
      switch (Objects.toString(choice.action, "")) {
        case "skip" -> db.update("update entries set sync_state='deferred' where id=?", id);
        case "confirm" -> {
          if (old.get("manga") == null) throw new IllegalArgumentException("Select a match first.");
          db.update("update entries set sync_state='matched' where id=?", id);
        }
        case "link", "unlink" -> {
          Long target = null;
          if ("link".equals(choice.action)) {
            if (choice.manga == null) throw new IllegalArgumentException("Select a match first.");
            target = catalogue.canonical(choice.manga);
            library.compatible((String)old.get("edition"),target);
            db.queryForObject("select id from catalogue where id=?", Long.class, target);
            if (db.queryForObject(
                    "select count(*) from entries where owner=? and manga=? and id<>?",
                    Long.class,
                    account,
                    target,
                    id)
                > 0)
              throw new IllegalArgumentException(
                  "Already linked to a different entry. Check its edition before unlinking it.");
          }
          boolean reset = target == null || !target.equals(old.get("manga"));
          if (reset)
            db.update(
                """
                update entries set external_cover=null,source_url=if(feed_override like 'local:%',source_url,null),
                feed_override=if(feed_override like 'local:%' or feed_override='off',feed_override,null) where id=?
                """,
                id);
          db.update(
              "update entries set manga=?,edition=?,sync_state=? where id=?",
              target,
              target == null ? format(choice.format) : old.get("edition"),
              target == null ? "review" : "matched",
              id);
          if (target != null) Library.adoptFavorite(db, id);
        }
        default -> throw new IllegalArgumentException("Choose a match action.");
      }
      db.update("update entries set revision=revision+1,modified=now(6) where id=?", id);
      db.update(
          "update prior_matches p join entries e on e.id=p.entry_id set p.after_revision=e.revision"
              + " where e.id=?",
          id);
    }
    releases.queue((String) library.one(account, id).get("feed"));
  }
}
