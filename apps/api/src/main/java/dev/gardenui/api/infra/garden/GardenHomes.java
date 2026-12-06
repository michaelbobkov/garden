package dev.gardenui.api.infra.garden;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Per-invocation HOME for the Garden CLI (threat D3). Garden keeps a global config store in {@code
 * $HOME/.garden} guarded only by an in-process lock, so concurrent CLI processes (a status poll
 * during a deploy) can corrupt it and crash. Each lease is a fresh HOME under {@code
 * <shared>/.garden-ui/homes}; the extracted Garden runtime ({@code XDG_DATA_HOME}) and the
 * downloaded tools cache ({@code .garden/tools}, symlinked) stay shared so nothing is
 * re-downloaded.
 */
public final class GardenHomes {

  private static final Logger log = LoggerFactory.getLogger(GardenHomes.class);

  private final Path shared;
  private final Path leases;
  private final Path sharedTools;
  private final Path dataHome;

  public GardenHomes(Path sharedHome) {
    this.shared = sharedHome.toAbsolutePath().normalize();
    this.leases = shared.resolve(".garden-ui").resolve("homes");
    this.sharedTools = shared.resolve(".garden").resolve("tools");
    this.dataHome = shared.resolve(".local").resolve("share");
  }

  public Lease lease() {
    try {
      Files.createDirectories(leases);
      Files.createDirectories(sharedTools);
      Path home = Files.createDirectory(leases.resolve(UUID.randomUUID().toString()));
      Path gardenDir = Files.createDirectory(home.resolve(".garden"));
      try {
        Files.createSymbolicLink(gardenDir.resolve("tools"), sharedTools);
      } catch (UnsupportedOperationException | IOException e) {
        // e.g. Windows without symlink privilege: tools are then downloaded per invocation.
        log.debug("tools cache not shared: {}", e.getClass().getSimpleName());
      }
      return new DirLease(home, dataHome);
    } catch (IOException e) {
      throw new UncheckedIOException("cannot create Garden home", e);
    }
  }

  /** One isolated HOME; {@link #close()} deletes it (never following the tools symlink). */
  public interface Lease extends AutoCloseable {
    Path home();

    Map<String, String> environment();

    @Override
    void close();
  }

  private record DirLease(Path home, Path dataHome) implements Lease {

    @Override
    public Map<String, String> environment() {
      return Map.of(
          "HOME", home.toString(),
          "USERPROFILE", home.toString(),
          "XDG_DATA_HOME", dataHome.toString());
    }

    @Override
    public void close() {
      try {
        Files.walkFileTree(
            home,
            new SimpleFileVisitor<>() {
              @Override
              public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                  throws IOException {
                Files.delete(file); // symlinks are deleted, not followed
                return FileVisitResult.CONTINUE;
              }

              @Override
              public FileVisitResult postVisitDirectory(Path dir, IOException exc)
                  throws IOException {
                Files.delete(dir);
                return FileVisitResult.CONTINUE;
              }
            });
      } catch (IOException e) {
        log.warn("could not delete Garden home ({})", e.getClass().getSimpleName());
      }
    }
  }
}
