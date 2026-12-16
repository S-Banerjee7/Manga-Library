package com.mangavault.common;

import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** On metered hosts, pause database polling between visits. Active imports renew the window. */
@Component
public class WorkWindow {
  private final long idleNanos;
  private volatile long touched = System.nanoTime();

  public WorkWindow(@Value("${vault.idle-seconds:0}") long seconds) {
    idleNanos = TimeUnit.SECONDS.toNanos(seconds);
  }

  public void active() {
    touched = System.nanoTime();
  }

  public boolean idle() {
    return idleNanos > 0 && System.nanoTime() - touched >= idleNanos;
  }
}
