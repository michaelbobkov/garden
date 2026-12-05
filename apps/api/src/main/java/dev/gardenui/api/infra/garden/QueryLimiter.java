package dev.gardenui.api.infra.garden;

import dev.gardenui.api.domain.error.GardenUnavailableException;
import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/** Bounds concurrent Garden CLI queries; callers wait at most {@code maxWait} (threat D1). */
public final class QueryLimiter {

  private final Semaphore permits;
  private final Duration maxWait;

  public QueryLimiter(int maxConcurrent, Duration maxWait) {
    this.permits = new Semaphore(maxConcurrent, true);
    this.maxWait = maxWait;
  }

  public <T> T call(Callable<T> task) {
    boolean acquired;
    try {
      acquired = permits.tryAcquire(maxWait.toMillis(), TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new GardenUnavailableException();
    }
    if (!acquired) {
      throw new GardenUnavailableException();
    }
    try {
      return task.call();
    } catch (RuntimeException e) {
      throw e;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new GardenUnavailableException();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    } finally {
      permits.release();
    }
  }
}
