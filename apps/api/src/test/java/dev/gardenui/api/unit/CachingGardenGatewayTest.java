package dev.gardenui.api.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.benmanes.caffeine.cache.Ticker;
import dev.gardenui.api.domain.error.GardenUnavailableException;
import dev.gardenui.api.domain.model.RunCommand;
import dev.gardenui.api.infra.garden.CachingGardenGateway;
import dev.gardenui.api.infra.garden.QueryLimiter;
import dev.gardenui.api.support.StubGardenGateway;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/** A-U5 · threat D1. */
class CachingGardenGatewayTest {

  private final StubGardenGateway delegate = new StubGardenGateway();
  private final AtomicLong nanos = new AtomicLong();
  private final Ticker ticker = nanos::get;
  private final CachingGardenGateway cache =
      new CachingGardenGateway(
          delegate,
          new CachingGardenGateway.Ttls(
              Duration.ofSeconds(300), Duration.ofSeconds(60), Duration.ofSeconds(15)),
          ticker);

  @Test
  void cachesWithinTtlAndReloadsAfter() {
    cache.statuses("local");
    cache.statuses("local");
    assertThat(delegate.statusCalls.get()).isEqualTo(1);
    nanos.addAndGet(Duration.ofSeconds(16).toNanos());
    cache.statuses("local");
    assertThat(delegate.statusCalls.get()).isEqualTo(2);
  }

  @Test
  void keysPerEnvironment() {
    cache.actions("local");
    cache.actions("gcp");
    cache.actions("local");
    assertThat(delegate.actionCalls.get()).isEqualTo(2);
  }

  @Test
  void failuresAreNotCached() {
    delegate.failure = new IllegalStateException("boom");
    assertThatThrownBy(() -> cache.project()).isInstanceOf(IllegalStateException.class);
    delegate.failure = null;
    assertThat(cache.project().name()).isEqualTo("garden-ui");
    assertThat(delegate.projectCalls.get()).isEqualTo(2);
  }

  @Test
  void executeInvalidatesStatusOfThatEnvironment() {
    cache.statuses("local");
    cache.execute(RunCommand.DEPLOY, "local", List.of("api"), line -> {}, Duration.ofSeconds(1));
    cache.statuses("local");
    assertThat(delegate.statusCalls.get()).isEqualTo(2);
  }

  @Test
  void concurrentMissesShareOneLoad() throws Exception {
    var start = new CountDownLatch(1);
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 20; i++) {
        pool.submit(() -> {
          start.await();
          return cache.actions("local");
        });
      }
      start.countDown();
      pool.shutdown();
      assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }
    assertThat(delegate.actionCalls.get()).isEqualTo(1);
  }

  @Test
  void queryLimiterRejectsWhenSaturated() throws Exception {
    var limiter = new QueryLimiter(1, Duration.ofMillis(50));
    var inside = new CountDownLatch(1);
    var release = new CountDownLatch(1);
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      pool.submit(() ->
          limiter.call(() -> {
            inside.countDown();
            release.await();
            return "x";
          }));
      assertThat(inside.await(2, TimeUnit.SECONDS)).isTrue();
      assertThatThrownBy(() -> limiter.call(() -> "y"))
          .isInstanceOf(GardenUnavailableException.class);
      release.countDown();
    }
    assertThat(limiter.call(() -> "z")).isEqualTo("z");
  }
}
