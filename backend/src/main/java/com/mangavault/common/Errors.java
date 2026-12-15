package com.mangavault.common;

import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
class Errors {
  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<?> invalid(IllegalArgumentException e) {
    return ResponseEntity.badRequest()
        .body(Map.of("message", Objects.toString(e.getMessage(), "Invalid input")));
  }

  @ExceptionHandler({DataIntegrityViolationException.class, IllegalStateException.class})
  ResponseEntity<?> conflict() {
    return ResponseEntity.status(409)
        .body(Map.of("message", "Duplicate or changed entry. Refresh before trying again."));
  }

  @ExceptionHandler({EmptyResultDataAccessException.class, NoSuchElementException.class})
  ResponseEntity<?> missing() {
    return ResponseEntity.status(404).body(Map.of("message", "Entry unavailable"));
  }
}
