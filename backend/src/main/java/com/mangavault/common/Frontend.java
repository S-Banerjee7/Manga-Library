package com.mangavault.common;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class Frontend {
  @GetMapping({
    "/library",
    "/title/{id}",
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
    "/settings"
  })
  String index() {
    return "forward:/index.html";
  }
}
