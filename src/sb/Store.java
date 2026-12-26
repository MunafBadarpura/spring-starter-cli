package sb;

import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.security.*;
import java.util.*;

final class Store {
  static final Path POM = Path.of("pom.xml");

  static String read() throws IOException {
    if (!Files.isRegularFile(POM, LinkOption.NOFOLLOW_LINKS) || Files.size(POM) > 4_194_304)
      throw new IOException("Expected a regular pom.xml under 4 MiB in this directory.");
    return Files.readString(POM);
  }

  static String hash(String text) throws Exception {
    return HexFormat.of()
        .formatHex(
            MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
  }

  static void write(Path target, String value) throws IOException {
    Path tmp = Files.createTempFile(target.toAbsolutePath().getParent(), ".sb-", ".tmp");
    try {
      Files.writeString(tmp, value);
      if (Files.exists(target)
          && Files.getFileAttributeView(tmp, PosixFileAttributeView.class) != null)
        Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(target));
      Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  static void commit(String before, String after) throws Exception {
    Path dir = Path.of(System.getProperty("user.home"), ".sb", "backups");
    Files.createDirectories(dir);
    String id = hash(POM.toRealPath().toString());
    Path backup = dir.resolve(id + ".bak");
    try (var channel =
            FileChannel.open(
                dir.resolve(id + ".lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        var lock = channel.tryLock()) {
      if (lock == null || !read().equals(before))
        throw new IOException("Another writer changed the POM. Retry.");
      if (after == null) {
        if (!Files.isRegularFile(backup)) throw new IOException("No backup for this project.");
        String text = Files.readString(backup);
        if (!text.startsWith(hash(before) + "\n"))
          throw new IOException("POM changed since last edit. Refusing undo.");
        after = text.substring(65);
        new Pom(after);
      }
      if (after.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 4_194_304)
        throw new IOException("POM too large.");
      write(backup, hash(after) + "\n" + before);
      if (!read().equals(before)) throw new IOException("POM changed during edit. Aborting.");
      write(POM, after);
    }
  }
}
