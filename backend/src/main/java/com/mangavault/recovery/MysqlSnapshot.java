package com.mangavault.recovery;

import java.io.*;
import java.sql.*;
import java.util.*;
import java.util.function.Consumer;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Logical dump for the application's InnoDB tables. Does not export server users or grants. */
final class MysqlSnapshot {
  static String quote(String s) {return "\u0060"+s.replace("\u0060","\u0060\u0060")+"\u0060";}
  static void write(Connection c,OutputStream stream, Consumer<String> stage)throws Exception {
    var out=new BufferedWriter(new OutputStreamWriter(stream,UTF_8),65536);
    var tables=new ArrayList<String>();
    var views=new ArrayList<String>();
    try(var s=c.createStatement()) {
      s.execute("SET SESSION time_zone='+00:00'");
      s.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ");
      s.execute("START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY");
      try {
        try(var rs=s.executeQuery("select table_name,engine,table_type from information_schema.tables where table_schema=database() order by table_name")){
          while(rs.next()){
            if("VIEW".equals(rs.getString(3))){views.add(rs.getString(1));continue;}
            if(!"InnoDB".equalsIgnoreCase(rs.getString(2)))throw new SQLException("Unsupported database object");
            tables.add(rs.getString(1));
          }
        }
        // A binary hex literal cannot be inserted directly into a native MySQL JSON column.
        // Discover the type before streaming, without relying on JDBC's LONGVARCHAR mapping.
        var jsonColumns=new HashMap<String,Set<String>>();
        try(var rs=s.executeQuery("select table_name,column_name from information_schema.columns where table_schema=database() and data_type='json'")){
          while(rs.next())jsonColumns.computeIfAbsent(rs.getString(1),k->new HashSet<>()).add(rs.getString(2));
        }
        if(!views.contains("reading_sources") || !tables.containsAll(List.of(
            "flyway_schema_history","accounts","catalogue","entries","history","chapters","jobs","items",
            "feedback","artwork","release_feeds","discover_pool","reader_marks","discovery_bans","moderation_log",
            "telegram_links","telegram_updates","lily_preferences","lily_tracking","lily_events","lily_milestones","lily_inbox")))
          throw new SQLException("Incomplete application schema");
        try(var schema=s.executeQuery("select version from flyway_schema_history where success=1 and version is not null order by installed_rank desc limit 1")){
          if(schema.next()){
            int v=Integer.parseInt(schema.getString(1));
            if(v>=34&&(!jsonColumns.getOrDefault("entries",Set.of()).contains("reader_destinations")
                ||!jsonColumns.getOrDefault("catalogue",Set.of()).contains("default_destinations")))
              throw new SQLException("Missing reading destination columns");
            if(v>=33 && !tables.contains("history_defaults"))throw new SQLException("Missing reading preferences");
            if(v>=32 && !tables.containsAll(List.of("review_jobs","review_steps","lily_report_settings","lily_reports")))throw new SQLException("Incomplete review inventory");
            if(v>=31 && !tables.containsAll(List.of("code_limits","lily_features","lily_feature_events","route_checks")))throw new SQLException("Incomplete capability inventory");
            if(v>=30 && !tables.containsAll(List.of("reading_delivery","delivery_settings")))throw new SQLException("Incomplete delivery inventory");
            if(v>=29 && !tables.containsAll(List.of("model_routes","model_calls","background_art")))throw new SQLException("Incomplete intelligence inventory");
            if(v>=28 && !tables.containsAll(List.of("moriarty_cases","chapter_evidence")))
              throw new SQLException("Incomplete evidence inventory");
            if(v>=27 && !tables.containsAll(List.of("moriarty_control","moriarty_reader","moriarty_usage","moriarty_actions")))
              throw new SQLException("Incomplete Moriarty inventory");
            if((v>=25 && !tables.contains("rereads")) ||
                (v>=26 && !tables.containsAll(List.of("source_registry","source_versions"))))
              throw new SQLException("Incomplete recovery inventory");
          }
        }
        out.write("SET NAMES utf8mb4;\nSET time_zone='+00:00';\nSET sql_mode='NO_AUTO_VALUE_ON_ZERO,STRICT_ALL_TABLES';\nSET FOREIGN_KEY_CHECKS=0;\n");
        int i=0;
        for(String table:tables){
          stage.accept("Exporting table "+(++i)+" of "+tables.size());
          String name=quote(table);
          try(var r=s.executeQuery("SHOW CREATE TABLE "+name)) {
            if(!r.next())throw new SQLException();
            out.write(r.getString(2)+";\n");
          }
          if(table.equals("access_tokens")||table.equals("code_limits")||table.equals("review_jobs")||table.equals("review_steps"))continue;
          s.setFetchSize(Integer.MIN_VALUE);
          try(var r=s.executeQuery("SELECT * FROM "+name)){
            var meta=r.getMetaData();
            int count=meta.getColumnCount();
            var cols=new StringJoiner(",");
            boolean[] json=new boolean[count+1];
            for(int a=1;a<=count;a++){
              cols.add(quote(meta.getColumnName(a)));
              json[a]=jsonColumns.getOrDefault(table,Set.of()).contains(meta.getColumnName(a))
                  ||"JSON".equalsIgnoreCase(meta.getColumnTypeName(a));
            }
            String insert="INSERT INTO "+name+" ("+cols+") VALUES (";
            long rows=0;
            while(r.next()){
              out.write(insert);
              for(int a=1;a<=count;a++){
                if(a>1)out.write(',');
                byte[] bytes=r.getBytes(a);
                if(bytes==null){out.write("NULL");continue;}
                switch(meta.getColumnType(a)){
                  case Types.TINYINT,Types.INTEGER,Types.BIGINT,Types.SMALLINT,Types.NUMERIC,
                       Types.BOOLEAN,Types.BIT,Types.DECIMAL,Types.FLOAT,Types.DOUBLE,Types.REAL -> {
                    String value=new String(bytes,UTF_8);
                    if(!value.matches("[-+0-9.eE]+"))throw new SQLException("Unsupported numeric encoding");
                    out.write(value);
                  }
                  default -> {
                    if(json[a])out.write("CONVERT(");
                    out.write("X'");
                    HexFormat.of().formatHex(out,bytes);
                    out.write("'");
                    if(json[a])out.write(" USING utf8mb4)");
                  }
                }
              }
              out.write(");\n");rows++;
            }
            out.write("-- "+name+" rows "+rows+"\n");
          }
          s.setFetchSize(0);
        }
        for(String name:views) {
          try(var r=s.executeQuery("SHOW CREATE VIEW "+quote(name))){
            if(!r.next())throw new SQLException("Missing view");
            String ddl=r.getString(2);
            int start=ddl.indexOf(" VIEW ");
            if(start<0)throw new SQLException("Unexpected view definition");
            out.write("CREATE SQL SECURITY INVOKER"+ddl.substring(start).replace(quote(c.getCatalog())+".","")+";\n");
          }
        }
        out.write("SET FOREIGN_KEY_CHECKS=1;\n-- MangaVault snapshot complete\n");
        out.flush();
      } finally {s.execute("ROLLBACK");}
    }
  }
}
