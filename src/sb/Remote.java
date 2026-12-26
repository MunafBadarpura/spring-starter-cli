package sb;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.w3c.dom.*;

final class Remote {
  static String encode(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8);
  }

  static byte[] get(String url) throws IOException {
    var c = (HttpURLConnection) URI.create(url).toURL().openConnection();
    c.setInstanceFollowRedirects(false);
    c.setRequestProperty("User-Agent", "sb-cli/" + Main.VERSION);
    c.setConnectTimeout(12000);
    c.setReadTimeout(30000);
    try {
      int status = c.getResponseCode();
      if (status != 200)
        throw new IOException(
            c.getURL().getHost()
                + " returned HTTP "
                + status
                + (status == 400
                    ? ". Check dependency IDs and available Java / Boot versions."
                    : ". Try again later."));
      try (var in = c.getInputStream()) {
        byte[] data = in.readNBytes(8_388_609);
        if (data.length > 8_388_608) throw new IOException("Response too large.");
        return data;
      }
    } catch (UnknownHostException e) {
      throw new IOException("Cannot resolve " + c.getURL().getHost()
          + ". Check your network and DNS settings.", e);
    } finally {
      c.disconnect();
    }
  }

  static void search(String query) throws Exception {
    if (!query.matches("[a-zA-Z0-9_. -]{1,100}"))
      throw new IOException("Enter a simple search term.");
    System.out.println("Local aliases (Boot 4)");
    new Catalog(4).print(query.toLowerCase(Locale.ROOT));
    System.out.println("Maven Central");
    var data =
        get("https://search.maven.org/solrsearch/select?q=" + encode(query) + "&rows=10&wt=xml");
    var results = Pom.parse(new String(data, StandardCharsets.UTF_8)).getElementsByTagName("doc");
    int count = 0;
    for (int i = 0; i < results.getLength(); i++) {
      Map<String, String> values = new HashMap<>();
      for (Element el : Pom.children((Element) results.item(i), "str"))
        values.put(el.getAttribute("name"), el.getTextContent());
      String g = values.getOrDefault("g", ""),
          a = values.getOrDefault("a", ""),
          v = values.getOrDefault("latestVersion", "");
      if (Catalog.valid(g) && Catalog.valid(a) && Catalog.valid(v)) {
        System.out.println(g + ":" + a + "@" + v);
        count++;
      }
    }
    if (count == 0) System.out.println("No matching coordinates.");
  }

  static String prompt(BufferedReader reader, String label, String fallback) throws IOException {
    System.out.print(label + " [" + fallback + "]: ");
    System.out.flush();
    String value = reader.readLine();
    if (value == null) throw new IOException("Input cancelled.");
    return value.isBlank() ? fallback : value.strip();
  }

  static String defaultJava(int runtime) {
    return runtime < 21 ? "17" : "21";
  }

  static void init(List<String> args) throws Exception {
    String target = defaultJava(Runtime.version().feature());
    Map<String, String> opts = new LinkedHashMap<>();
    String name = null;
    for (int i = 0; i < args.size(); i++) {
      String a = args.get(i);
      if (Set.of("--group", "--deps", "--java", "--boot").contains(a) && ++i < args.size()) {
        if (opts.put(a, args.get(i)) != null) throw new IOException("Repeated option " + a);
      } else if (a.startsWith("-") || name != null)
        throw new IOException("Invalid init argument " + a);
      else name = a;
    }
    if (name == null) {
      BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
      name = prompt(in, "Project", "demo");
      if (!opts.containsKey("--group")) opts.put("--group", prompt(in, "Group", "com.example"));
      if (!opts.containsKey("--java")) opts.put("--java", prompt(in, "Java", target));
      if (!opts.containsKey("--deps"))
        opts.put("--deps", prompt(in, "Dependencies, comma separated", "web"));
    }
    String group = opts.getOrDefault("--group", "com.example");
    String java = opts.getOrDefault("--java", target);
    if (!name.matches("[A-Za-z][A-Za-z0-9_-]{0,62}")
        || !group.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*")
        || !java.matches("[1-9][0-9]")
        || (opts.containsKey("--boot") && !Catalog.valid(opts.get("--boot"))))
      throw new IOException("Check project name, Java version, Boot version and group.");
    Path dest = Path.of(name).toAbsolutePath();
    if (Files.exists(dest, LinkOption.NOFOLLOW_LINKS))
      throw new IOException("Destination already exists: " + dest);
    Set<String> ids = new LinkedHashSet<>();
    for (String s : opts.getOrDefault("--deps", "").split(",")) {
      if (s.isBlank()) continue;
      if (!Catalog.valid(s.strip())) throw new IOException("Invalid dependency ID.");
      ids.add(
          switch (s.strip()) {
            case "postgres", "pg" -> "postgresql";
            case "jpa", "redis", "neo4j", "elasticsearch" -> "data-" + s.strip();
            case "mongo", "mongodb" -> "data-mongodb";
            case "amqp" -> "rabbitmq";
            default -> s.strip();
          });
    }
    String pkg = group + "." + name.replaceAll("[-_]", "").toLowerCase(Locale.ROOT);
    if (!javax.lang.model.SourceVersion.isName(pkg)
        || name.matches("(?i)(con|prn|aux|nul|com[1-9]|lpt[1-9])"))
      throw new IOException(
          "Choose a project name and group that form a valid Java package and directory.");
    String url =
        "https://start.spring.io/starter.zip?type=maven-project&language=java&artifactId="
            + encode(name)
            + "&name="
            + encode(name)
            + "&groupId="
            + encode(group)
            + "&javaVersion="
            + java
            + "&packageName="
            + encode(pkg)
            + "&dependencies="
            + encode(String.join(",", ids))
            + (opts.containsKey("--boot") ? "&bootVersion=" + encode(opts.get("--boot")) : "");
    System.out.println("Creating " + name + " via Spring Initializr...");
    byte[] archive = get(url);
    Path temp = Files.createTempDirectory(dest.getParent(), ".sb-init-");
    try {
      extract(archive, temp);
      Pom pom = new Pom(Files.readString(temp.resolve("pom.xml")));
      if (!name.equals(Pom.value(pom.project, "artifactId")))
        throw new IOException("Unexpected project in response.");
      Path wrapper = temp.resolve("mvnw");
      if (!Files.isRegularFile(wrapper) || !Files.isRegularFile(temp.resolve("mvnw.cmd")))
        throw new IOException("Missing Maven wrapper.");
      if (!Main.WINDOWS && !wrapper.toFile().setExecutable(true, true))
        throw new IOException("Cannot enable Maven wrapper.");
      Files.move(temp, dest);
      System.out.println(
          "Created " + dest + " (Boot " + pom.boot + "). Next: cd " + name + " then sb run");
    } finally {
      if (Files.exists(temp))
        try (var paths = Files.walk(temp)) {
          for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }
  }

  static void extract(byte[] data, Path root) throws IOException {
    int entries = 0, left = 32 * 1024 * 1024;
    try (var zip = new ZipInputStream(new ByteArrayInputStream(data))) {
      for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
        String name = e.getName();
        Path out = root.resolve(name).normalize();
        if (++entries > 500
            || name.contains("\\")
            || name.contains(":")
            || name.startsWith("/")
            || !out.startsWith(root)
            || out.equals(root)
            || Arrays.asList(name.split("/")).contains(".."))
          throw new IOException("Unsafe archive entry.");
        if (e.isDirectory()) {
          if (zip.read() != -1) throw new IOException("Invalid directory entry.");
          Files.createDirectories(out);
        } else {
          Files.createDirectories(out.getParent());
          try (var stream = Files.newOutputStream(out, StandardOpenOption.CREATE_NEW)) {
            byte[] buf = new byte[8192];
            for (int n; (n = zip.read(buf)) != -1; ) {
              if ((left -= n) < 0) throw new IOException("Archive too large.");
              stream.write(buf, 0, n);
            }
          }
        }
      }
    }
  }
}
