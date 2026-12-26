package sb;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

final class Pom {
  final String source, nl, unit;
  final Element project, deps;
  final Map<String, Element> direct = new LinkedHashMap<>();
  final Map<Element, Span> spans = new IdentityHashMap<>();
  final String boot;

  record Span(int start, int close, int end) {}

  static Document parse(String xml) throws Exception {
    var factory = DocumentBuilderFactory.newInstance();
    factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    factory.setFeature(javax.xml.XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_DTD, "");
    factory.setAttribute(javax.xml.XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    var builder = factory.newDocumentBuilder();
    builder.setErrorHandler(
        new org.xml.sax.helpers.DefaultHandler() {
          @Override
          public void error(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException {
            throw e;
          }

          @Override
          public void fatalError(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException {
            throw e;
          }
        });
    return builder.parse(new InputSource(new StringReader(xml)));
  }

  static List<Element> children(Element e, String tag) {
    List<Element> out = new ArrayList<>();
    if (e != null)
      for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
        if (n instanceof Element child && child.getTagName().equals(tag)) out.add(child);
    return out;
  }

  static Element child(Element e, String tag) {
    var list = children(e, tag);
    if (list.size() > 1) throw new IllegalArgumentException("Ambiguous XML element " + tag);
    return list.isEmpty() ? null : list.get(0);
  }

  static String value(Element e, String tag) {
    Element c = child(e, tag);
    return c == null ? "" : c.getTextContent().strip();
  }

  static String key(Element e) {
    return value(e, "groupId") + ":" + value(e, "artifactId");
  }

  Pom(String source) throws Exception {
    this.source = source;
    nl = source.contains("\r\n") ? "\r\n" : "\n";
    String xml = source.startsWith("\uFEFF") ? source.substring(1) : source;
    if (xml.matches("(?is)^<\\?xml[^>]*encoding\\s*=\\s*['\"](?!utf-8['\"]).*"))
      throw new IOException("Only UTF-8 POMs are supported.");
    Document doc = parse(xml);
    project = doc.getDocumentElement();
    if (!project.getTagName().equals("project") || !"4.0.0".equals(value(project, "modelVersion")))
      throw new IOException("Expected a Maven 4.0.0 model in pom.xml.");
    String indent = "";
    Matcher m = Pattern.compile("(?m)^([ \\t]+)<modelVersion>").matcher(source);
    if (m.find()) indent = m.group(1);
    unit = indent.isEmpty() ? "    " : indent;
    index(doc);
    deps = child(project, "dependencies");
    for (Element e : children(deps, "dependency")) {
      if (direct.put(key(e), e) != null)
        throw new IOException(
            "Duplicate or classified dependency " + key(e) + ". Resolve manually.");
    }
    Element parent = child(project, "parent");
    String v =
        key(parent).equals(Catalog.BOOT + ":spring-boot-starter-parent")
            ? value(parent, "version")
            : "";
    for (Element e :
        children(child(child(project, "dependencyManagement"), "dependencies"), "dependency"))
      if (key(e).equals(Catalog.BOOT + ":spring-boot-dependencies")
          && value(e, "scope").equals("import")
          && value(e, "type").equals("pom")) v = value(e, "version");
    if (v.matches("\\$\\{[\\w.-]+}"))
      v = value(child(project, "properties"), v.substring(2, v.length() - 1));
    boot = v;
  }

  // Pair validated DOM elements with original character ranges. Never serialize the full POM.
  void index(Document doc) throws IOException {
    NodeList elements = doc.getElementsByTagName("*");
    Deque<Element> stack = new ArrayDeque<>();
    int count = 0, pos = 0;
    while ((pos = source.indexOf('<', pos)) >= 0) {
      String skip =
          source.startsWith("<!--", pos)
              ? "-->"
              : source.startsWith("<![CDATA[", pos)
                  ? "]]>"
                  : source.startsWith("<?", pos) ? "?>" : null;
      if (skip != null) {
        pos = source.indexOf(skip, pos + 2) + skip.length();
        continue;
      }
      int end = pos + 1;
      while (source.charAt(end) != '>') {
        char c = source.charAt(end);
        if (c == '"' || c == '\'') end = source.indexOf(c, end + 1);
        end++;
      }
      if (source.charAt(pos + 1) == '/') {
        Element e = stack.pop();
        spans.put(e, new Span(spans.get(e).start, pos, end + 1));
      } else {
        Element e = (Element) elements.item(count++);
        if (e == null || !source.startsWith(e.getTagName(), pos + 1))
          throw new IOException("Cannot map POM structure.");
        spans.put(e, new Span(pos, -1, end + 1));
        if (source.charAt(end - 1) != '/') stack.push(e);
      }
      pos = end + 1;
    }
    if (!stack.isEmpty() || count != elements.getLength())
      throw new IOException("Cannot map POM structure.");
  }

  int major() {
    if (!boot.matches("(3\\.[0-9]+|4\\.[0-9]+)\\..*"))
      throw new IllegalArgumentException(
          "Aliases require a Boot 3 or 4 parent or imported BOM. Use explicit"
              + " group:artifact@version.");
    return boot.charAt(0) - '0';
  }

  String edit(Dep d, boolean remove) throws Exception {
    Element found = direct.get(d.key());
    if (remove) {
      if (found == null) return source;
      if (child(found, "classifier") != null || !Set.of("", "jar").contains(value(found, "type")))
        throw new IOException("Remove classified or non-JAR dependencies manually.");
      Span s = spans.get(found);
      int from = s.start, to = s.end;
      int line = source.lastIndexOf('\n', from) + 1;
      if (source.substring(line, from).isBlank() && source.startsWith(nl, to)) {
        from = line;
        to += nl.length();
      }
      return source.substring(0, from) + source.substring(to);
    }
    if (found != null) {
      if (!d.version().isEmpty() && !d.version().equals(value(found, "version")))
        throw new IOException("Already declared with a different version policy: " + d.key());
      return source;
    }
    String body = unit.repeat(2) + d.xml(unit, nl).replace(nl, nl + unit.repeat(2));
    if (deps == null)
      return insert(
          project, unit + "<dependencies>" + nl + body + nl + unit + "</dependencies>", "");
    Span s = spans.get(deps);
    if (s.close < 0)
      return source.substring(0, s.end - 2)
          + ">"
          + nl
          + body
          + nl
          + unit
          + "</dependencies>"
          + source.substring(s.end);
    return insert(deps, body, unit);
  }

  String insert(Element parent, String body, String closingIndent) {
    int pos = spans.get(parent).close;
    int line = source.lastIndexOf('\n', pos) + 1;
    if (source.substring(line, pos).isBlank())
      return source.substring(0, line) + body + nl + source.substring(line);
    return source.substring(0, pos) + nl + body + nl + closingIndent + source.substring(pos);
  }
}
