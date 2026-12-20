package com.mangavault;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Vault {
  public static void main(String[] args) {
    if ("true".equalsIgnoreCase(System.getenv("VAULT_MAINTENANCE"))) {
      try {
        pause(Integer.parseInt(System.getenv().getOrDefault("PORT", "10000")));
        System.out.println("Maintenance active. No application jobs or database connections started.");
        return;
      } catch (java.io.IOException e) {
        throw new IllegalStateException("Maintenance listener unavailable", e);
      }
    }
    SpringApplication.run(Vault.class, args);
  }

  // Render must retire the previous writer before the migration deployment starts.
  static com.sun.net.httpserver.HttpServer pause(int port) throws java.io.IOException {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress(port), 32);
    server.createContext("/", exchange -> {
      try (exchange) {
        var headers = exchange.getResponseHeaders();
        headers.set("Cache-Control", "no-store");
        headers.set("Content-Type", "text/html; charset=UTF-8");
        headers.set("Retry-After", "120");
        var page = """
            <!doctype html><html lang="en"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Glypharyn · Maintenance</title>
            <body style="background:#100f19;color:#eee;font:18px/1.6 system-ui;padding:10vw">
            <strong style="color:#ffa0c1">Glypharyn</strong><h1>Library update in progress</h1>
            Please come back in a few minutes. Reading and account changes are paused.</body></html>
            """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        boolean health = exchange.getRequestMethod().equals("GET") &&
            exchange.getRequestURI().getPath().equals("/index.html");
        exchange.sendResponseHeaders(health ? 200 : 503, page.length);
        exchange.getResponseBody().write(page);
      }
    });
    server.start();
    return server;
  }
}
