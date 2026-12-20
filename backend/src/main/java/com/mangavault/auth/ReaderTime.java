package com.mangavault.auth;

import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/account/time-zone")
public class ReaderTime {
  final Owner owner;
  final JdbcTemplate db;
  static final String DEFAULT="Asia/Kolkata";
  static final Set<String> VALID=ZoneId.getAvailableZoneIds();

  public static ZoneId zone(JdbcTemplate db,long reader){
    String name=db.queryForObject("select reader_zone from accounts where id=?",String.class,reader);
    return ZoneId.of(name!=null && VALID.contains(name)?name:DEFAULT);
  }
  public static long midnight(JdbcTemplate db,long reader){
    var z=zone(db,reader);
    return LocalDate.now(z).atStartOfDay(z).toEpochSecond();
  }
  record Choice(String zone,boolean detect){}
  @PostMapping
  Map<String,String> choose(@RequestBody Choice choice){
    long id=owner.id();
    String name=choice.zone();
    if(choice.detect&&"Asia/Calcutta".equals(name))name=DEFAULT;
    if(name!=null && VALID.contains(name) && name.length()<=80){
      db.update("update accounts set reader_zone=? where id=?"+(choice.detect?" and reader_zone is null and role<>'ADMIN'":""),name,id);
    }else if(!choice.detect)throw new IllegalArgumentException("Choose a city from the time zone list.");
    return Map.of("zone",zone(db,id).getId());
  }
  @GetMapping
  List<String> options(){
    return VALID.stream().filter(s->s.contains("/")||s.equals("UTC")).sorted().toList();
  }
}
