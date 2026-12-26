package sb;

import java.util.*;

record Dep(String group, String artifact, String version, String scope, boolean optional) {
  String key() {
    return group + ":" + artifact;
  }

  String display() {
    return key() + (version.isEmpty() ? "" : "@" + version) + " [" + scope + "]";
  }

  String xml(String indent, String nl) {
    List<String> tags = new ArrayList<>();
    tags.add("<groupId>" + group + "</groupId>");
    tags.add("<artifactId>" + artifact + "</artifactId>");
    if (!version.isEmpty()) tags.add("<version>" + version + "</version>");
    if (!scope.equals("compile")) tags.add("<scope>" + scope + "</scope>");
    if (optional) tags.add("<optional>true</optional>");
    return "<dependency>" + nl + indent + String.join(nl + indent, tags) + nl + "</dependency>";
  }
}

final class Catalog {
  private final Map<String, Dep> aliases = new TreeMap<>();
  static final String BOOT = "org.springframework.boot";

  Catalog(int major) {
    for (String id :
        ("actuator validation cache integration freemarker graphql activemq rsocket mail websocket"
             + " batch thymeleaf webflux jdbc mustache security jersey jooq hateoas artemis quartz"
             + " pulsar data-redis-reactive data-cassandra data-cassandra-reactive"
             + " data-couchbase-reactive data-ldap data-neo4j data-rest data-couchbase data-jpa"
             + " data-jdbc data-redis data-r2dbc data-mongodb data-mongodb-reactive"
             + " data-elasticsearch")
            .split(" ")) {
      starter(id, id);
    }
    starter("web", major == 4 ? "webmvc" : "web");
    starter("rabbitmq", "amqp");
    if (major == 4) starter("kafka", "kafka");
    else put("kafka", "org.springframework.kafka", "spring-kafka", "compile", false);
    put("test", BOOT, "spring-boot-starter-test", "test", false);
    put("lombok", "org.projectlombok", "lombok", "provided", true);
    put("devtools", BOOT, "spring-boot-devtools", "runtime", true);
    put("docker-compose", BOOT, "spring-boot-docker-compose", "runtime", true);
    put("kafka-streams", "org.apache.kafka", "kafka-streams", "compile", false);
    put("postgresql", "org.postgresql", "postgresql", "runtime", false);
    put("mysql", "com.mysql", "mysql-connector-j", "runtime", false);
    put("h2", "com.h2database", "h2", "runtime", false);
    put("mariadb", "org.mariadb.jdbc", "mariadb-java-client", "runtime", false);
    put("sqlserver", "com.microsoft.sqlserver", "mssql-jdbc", "runtime", false);
    put("hsql", "org.hsqldb", "hsqldb", "runtime", false);
    put("derby", "org.apache.derby", "derby", "runtime", false);
    put("db2", "com.ibm.db2", "jcc", "runtime", false);
    for (String pair :
        "postgres:postgresql pg:postgresql jpa:data-jpa redis:data-redis mongo:data-mongodb mongodb:data-mongodb elasticsearch:data-elasticsearch neo4j:data-neo4j amqp:rabbitmq"
            .split(" ")) {
      String[] p = pair.split(":");
      aliases.put(p[0], aliases.get(p[1]));
    }
  }

  private void starter(String alias, String name) {
    put(alias, BOOT, "spring-boot-starter-" + name, "compile", false);
  }

  private void put(String alias, String group, String artifact, String scope, boolean optional) {
    aliases.put(alias, new Dep(group, artifact, "", scope, optional));
  }

  void print(String query) {
    aliases.forEach(
        (a, d) -> {
          if ((a + " " + d.key()).contains(query)) System.out.printf("%-26s %s%n", a, d.display());
        });
  }

  Dep resolve(String input, boolean remove) {
    String[] spec = input.split("@", -1);
    if (spec.length > 2 || (spec.length == 2 && (remove || !valid(spec[1]))))
      throw new IllegalArgumentException(
          "Use alias or group:artifact with optional @version for additions.");
    Dep d = aliases.get(spec[0]);
    String version = spec.length == 2 ? spec[1] : "";
    if (d != null) return new Dep(d.group(), d.artifact(), version, d.scope(), d.optional());
    String[] ga = spec[0].split(":", -1);
    if (ga.length != 2 || !valid(ga[0]) || !valid(ga[1]) || (!remove && version.isEmpty()))
      throw new IllegalArgumentException(
          "Unknown dependency '" + input + "'. Try sb aliases or group:artifact@version.");
    return new Dep(ga[0], ga[1], version, "compile", false);
  }

  static boolean valid(String s) {
    return s.matches("[A-Za-z0-9][A-Za-z0-9._+-]{0,199}");
  }
}
