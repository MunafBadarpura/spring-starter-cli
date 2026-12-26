package sb;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.w3c.dom.Element;

public final class Main {
  static final String VERSION = "0.1.2";
  static final boolean WINDOWS = File.separatorChar == '\\';
  static final String HELP =
      """
      sb  |  Spring Boot projects for Maven
      Usage
        sb init [name] [--group com.example] [--java 21] [--boot VERSION] [--deps web,jpa]
          Default Java target is 17 on JDK 17-20 and 21 on newer JDKs.
        sb i redis postgres [--dry-run]             Add managed dependencies
        sb i group:artifact@version                 Add a pinned dependency
        sb remove redis group:artifact [--dry-run] Remove direct dependencies
        sb list                                    Show direct dependencies
        sb aliases [filter]                        Browse built-in aliases
        sb search keyword                          Search aliases and Maven Central
        sb undo                                    Restore the previous POM
        sb doctor                                  Check project basics
        sb run | build | test | clean | verify     Execute Maven in a trusted project
        sb --version                               Show version

      Edits are local. Run sb test or sb verify to resolve and check the build.
      """;

  public static void main(String[] argv) {
    try {
      int status = dispatch(new ArrayList<>(Arrays.asList(argv)));
      if (status != 0) System.exit(status);
    } catch (Exception e) {
      System.err.println(
          "sb: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
      System.exit(1);
    }
  }

  static int dispatch(List<String> args) throws Exception {
    String cmd = args.isEmpty() ? "help" : args.remove(0);
    switch (cmd) {
      case "help", "--help", "-h" -> System.out.print(HELP);
      case "--version", "version", "-v" -> System.out.println("sb " + VERSION);
      case "init" -> Remote.init(args);
      case "search" -> {
        if (args.isEmpty()) throw new IOException("Usage: sb search keyword");
        Remote.search(String.join(" ", args));
      }
      case "aliases" -> {
        int major = Files.exists(Store.POM) ? new Pom(Store.read()).major() : 4;
        System.out.println("Boot " + major + " aliases");
        new Catalog(major).print(String.join(" ", args));
      }
      case "i", "add", "install", "remove", "rm", "uninstall" -> {
        boolean dry = args.remove("--dry-run");
        if (args.isEmpty())
          throw new IOException("Supply at least one dependency. See sb aliases.");
        boolean remove = Set.of("remove", "rm", "uninstall").contains(cmd);
        String before = Store.read();
        String after = edit(before, args, remove);
        if (before.equals(after)) System.out.println("No changes.");
        else if (dry) System.out.println("Preview only. No files changed.");
        else {
          Store.commit(before, after);
          System.out.println("Updated pom.xml. Run sb test to resolve, or sb undo to revert.");
        }
      }
      default -> {
        if (!args.isEmpty()) throw new IOException("Unexpected arguments. See sb help.");
        switch (cmd) {
          case "list", "ls" -> {
            Pom p = new Pom(Store.read());
            if (p.direct.isEmpty()) System.out.println("No direct dependencies.");
            for (Element e : p.direct.values()) {
              String version = Pom.value(e, "version"), scope = Pom.value(e, "scope");
              System.out.println(
                  Pom.key(e)
                      + (version.isEmpty() ? "" : "@" + version)
                      + " ["
                      + (scope.isEmpty() ? "compile" : scope)
                      + "]");
            }
          }
          case "undo" -> {
            Store.commit(Store.read(), null);
            System.out.println("Restored previous pom.xml.");
          }
          case "doctor" -> {
            System.out.println("Java " + Runtime.version());
            Pom p = new Pom(Store.read());
            System.out.println(
                "Boot "
                    + (p.boot.isEmpty() ? "not detected" : p.boot)
                    + " | "
                    + p.direct.size()
                    + " direct dependencies");
            System.out.println("Maven command: " + executable());
            String target = Pom.value(Pom.child(p.project, "properties"), "java.version");
            if (target.matches("[0-9]+") && Integer.parseInt(target) > Runtime.version().feature())
              throw new IOException("Project requires Java " + target + " or later.");
            System.out.println("POM parsed. Use sb verify for Maven checks.");
          }
          case "run", "test", "build", "clean", "verify" -> {
            Store.read();
            String goal =
                switch (cmd) {
                  case "run" -> "spring-boot:run";
                  case "build" -> "package";
                  default -> cmd;
                };
            String exe = executable();
            List<String> command =
                WINDOWS
                    ? List.of("cmd.exe", "/d", "/c", exe, goal)
                    : exe.equals("./mvnw") ? List.of("sh", exe, goal) : List.of(exe, goal);
            return new ProcessBuilder(command).inheritIO().start().waitFor();
          }
          default -> throw new IOException("Unknown command. See sb help.");
        }
      }
    }
    return 0;
  }

  static String executable() {
    if (WINDOWS) return Files.isRegularFile(Path.of("mvnw.cmd")) ? ".\\mvnw.cmd" : "mvn.cmd";
    return Files.isRegularFile(Path.of("mvnw")) ? "./mvnw" : "mvn";
  }

  static String edit(String before, List<String> args, boolean remove) throws Exception {
    Pom p = new Pom(before);
    List<String> changes = new ArrayList<>();
    for (String arg : args) {
      Catalog catalog = new Catalog(arg.contains(":") ? 4 : p.major());
      Dep dep = catalog.resolve(arg, remove);
      String next = p.edit(dep, remove);
      if (next.equals(p.source))
        changes.add("= " + dep.key() + (remove ? " absent" : " already declared"));
      else {
        p = new Pom(next);
        if (p.direct.containsKey(dep.key()) == remove)
          throw new IOException("POM verification failed.");
        changes.add(remove ? "- " + dep.key() : "+ " + dep.display());
      }
    }
    changes.forEach(System.out::println);
    return p.source;
  }
}
