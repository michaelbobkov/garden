package dev.gardenui.api.integration;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gardenui.api.infra.garden.GardenHomes;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * A-I3 · threat D3: Garden's global config store ($HOME/.garden/global-config.json) is not safe for
 * concurrent CLI processes, so every invocation gets its own HOME while the extracted runtime
 * (XDG_DATA_HOME) and the downloaded tools cache stay shared.
 */
@DisabledOnOs(OS.WINDOWS)
class GardenHomesIT {

  @TempDir Path shared;

  @Test
  void leasesAreDistinctIsolatedHomesUnderTheSharedHome() {
    var homes = new GardenHomes(shared);
    try (var a = homes.lease();
        var b = homes.lease()) {
      assertThat(a.home()).isNotEqualTo(b.home());
      assertThat(a.home()).startsWith(shared).isDirectory();
      assertThat(a.environment())
          .containsEntry("HOME", a.home().toString())
          .containsEntry("USERPROFILE", a.home().toString())
          .containsEntry("XDG_DATA_HOME", shared.resolve(".local/share").toString());
    }
  }

  @Test
  void toolsCacheIsSharedAndSurvivesTheLease() throws IOException {
    var homes = new GardenHomes(shared);
    Path leaseHome;
    try (var lease = homes.lease()) {
      leaseHome = lease.home();
      Path tools = lease.home().resolve(".garden/tools");
      assertThat(Files.isSymbolicLink(tools)).isTrue();
      Files.writeString(tools.resolve("kubectl.marker"), "x");
    }
    assertThat(leaseHome).doesNotExist();
    assertThat(shared.resolve(".garden/tools/kubectl.marker")).exists();
  }
}
