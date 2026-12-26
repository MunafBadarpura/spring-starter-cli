package sb;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public final class Tests {
  static int passed;

  static void check(boolean b) {
    if (!b) throw new AssertionError("Failed check " + (passed + 1));
    passed++;
  }

  interface Action {
    void run() throws Exception;
  }

  static void reject(Action fn) throws Exception {
    try {
      fn.run();
    } catch (IOException | IllegalArgumentException | org.xml.sax.SAXException expected) {
      passed++;
      return;
    }
    throw new AssertionError("Expected refusal at check " + (passed + 1));
  }

  static byte[] zip(String entry) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (var z = new ZipOutputStream(bytes)) {
      z.putNextEntry(new ZipEntry(entry));
      z.write(42);
    }
    return bytes.toByteArray();
  }

  static final String HEAD = "<project><modelVersion>4.0.0</modelVersion>";
  static final String PARENT =
      "<parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId><version>3.5.0</version></parent>";
  static final String END = "</project>";

  public static void main(String[] args) throws Exception {
    check(Remote.defaultJava(17).equals("17"));
    check(Remote.defaultJava(20).equals("17"));
    check(Remote.defaultJava(21).equals("21"));
    check(Remote.defaultJava(25).equals("21"));
    Catalog c = new Catalog(3);
    check(c.resolve("web", false).artifact().equals("spring-boot-starter-web"));
    check(new Catalog(4).resolve("web", false).artifact().equals("spring-boot-starter-webmvc"));
    check(new Catalog(4).resolve("kafka", false).artifact().equals("spring-boot-starter-kafka"));
    check(c.resolve("kafka", false).group().equals("org.springframework.kafka"));
    check(c.resolve("postgres", false).scope().equals("runtime"));
    check(c.resolve("postgres", false).equals(c.resolve("pg", false)));
    check(c.resolve("lombok@1.18.36", false).version().equals("1.18.36"));
    reject(() -> c.resolve("fake", false));
    reject(() -> c.resolve("g:a@<bad>", false));
    reject(() -> c.resolve("g:a", false));
    reject(() -> c.resolve("pg@1", true));
    reject(() -> new Pom("<!DOCTYPE project>" + HEAD + END));
    reject(() -> new Pom(HEAD + "<dependencies/><dependencies/>" + END));
    reject(() -> new Pom(HEAD + END).major());
    String bom =
        HEAD
            + "<properties><boot>4.0.1</boot></properties><dependencyManagement><dependencies><dependency>"
            + "<groupId>org.springframework.boot</groupId><artifactId>spring-boot-dependencies</artifactId>"
            + "<version>${boot}</version><type>pom</type><scope>import</scope></dependency></dependencies></dependencyManagement>"
            + END;
    check(new Pom(bom).major() == 4);
    String initial = HEAD + PARENT + END;
    String added = Main.edit(initial, List.of("redis", "pg", "postgres", "a.b:c@2.0"), false);
    check(new Pom(added).direct.size() == 3);
    check(Main.edit(added, List.of("redis", "a.b:c@2.0"), false).equals(added));
    reject(() -> Main.edit(added, List.of("a.b:c@3"), false));
    reject(() -> Main.edit(initial, List.of("pg", "bogus"), false));
    check(new Pom(Main.edit(added, List.of("pg", "a.b:c"), true)).direct.size() == 1);
    String nested =
        "<build><plugins><plugin><dependencies><dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId></dependency></dependencies></plugin></plugins></build>";
    String tricky =
        "\uFEFF"
            + HEAD
            + PARENT
            + "\r\n<!-- <dependencies/> -->\r\n<description><![CDATA[<fake/>]]></description>\r\n"
            + nested
            + "\r\n<dependencies />\r\n"
            + END;
    String result = Main.edit(tricky, List.of("pg"), false);
    check(result.contains(nested) && result.startsWith("\uFEFF"));
    check(!result.replace("\r\n", "").contains("\n"));
    check(Main.edit(result, List.of("pg"), true).contains(nested));
    check(new Pom(result).direct.size() == 1);
    check(Main.edit(tricky, List.of("pg"), true).equals(tricky));
    Path dir = Files.createTempDirectory("sb-tests-");
    try {
      reject(() -> Remote.extract(zip("../oops"), dir));
      reject(() -> Remote.extract(zip("/tmp/unsafe"), dir));
      reject(() -> Remote.extract(zip("..\\unsafe"), dir));
      Remote.extract(zip("file"), dir);
      check(Files.size(dir.resolve("file")) == 1);
      reject(() -> Remote.extract(zip("file"), dir));
      Path p = dir.resolve("pom.xml");
      Files.writeString(p, initial);
      run(dir, 0, "i", "redis", "--dry-run");
      check(Files.readString(p).equals(initial));
      run(dir, 1, "i", "redis", "invalid");
      check(Files.readString(p).equals(initial));
      run(dir, 0, "i", "redis");
      String first = Files.readString(p);
      check(!first.equals(initial));
      run(dir, 0, "undo");
      check(Files.readString(p).equals(initial));
      run(dir, 0, "undo");
      check(Files.readString(p).equals(first));
      Files.writeString(p, first + " ");
      run(dir, 1, "undo");
      check(Files.readString(p).equals(first + " "));
      run(dir, 1, "init", "bad/path");
      run(dir, 1, "init", "file");
      run(dir, 1, "init", "class");
      run(dir, 1, "init", "CON");
      run(dir, 1, "init", "shop", "--group", "com.int");
      run(dir, 1, "build", "-X");
      run(dir, 0, "doctor");
      run(dir, 0, "list");
    } finally {
      try (var paths = Files.walk(dir)) {
        for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
      }
    }
    System.out.println("Passed " + passed + " checks.");
  }

  static void run(Path dir, int status, String... args) throws Exception {
    List<String> cmd =
        new ArrayList<>(
            List.of(
                Path.of(System.getProperty("java.home"), "bin", Main.WINDOWS ? "java.exe" : "java")
                    .toString(),
                "-Duser.home=" + dir,
                "-jar",
                Path.of("bin", "sb.jar").toAbsolutePath().toString()));
    cmd.addAll(List.of(args));
    Process p = new ProcessBuilder(cmd).directory(dir.toFile()).redirectErrorStream(true).start();
    String log = new String(p.getInputStream().readAllBytes());
    if (p.waitFor() != status) throw new AssertionError(log);
    passed++;
  }
}
