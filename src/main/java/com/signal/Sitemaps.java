package com.signal;

import static com.signal.Domain.*;

import java.io.*;
import java.util.*;
import java.util.function.Function;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;

@Component
public class Sitemaps {
  public record Parsed(boolean index, List<String> locations) {}

  public Parsed parse(byte[] xml) throws Exception {
    var f = DocumentBuilderFactory.newInstance();
    f.setNamespaceAware(true);
    f.setXIncludeAware(false);
    f.setExpandEntityReferences(false);
    f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
    f.setFeature("http://xml.org/sax/features/external-general-entities", false);
    f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
    f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    var builder = f.newDocumentBuilder();
    builder.setErrorHandler(
        new org.xml.sax.helpers.DefaultHandler() {
          @Override
          public void fatalError(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException {
            throw e;
          }
        });
    var doc = builder.parse(new InputSource(new ByteArrayInputStream(xml)));
    String root = doc.getDocumentElement().getLocalName();
    if (!Set.of("sitemapindex", "urlset").contains(root))
      throw new IOException("Unsupported sitemap root");
    List<String> locations = new ArrayList<>();
    var nodes = doc.getDocumentElement().getChildNodes();
    for (int i = 0; i < nodes.getLength(); i++)
      if (nodes.item(i) instanceof org.w3c.dom.Element e) {
        String expected = root.equals("sitemapindex") ? "sitemap" : "url";
        if (!expected.equals(e.getLocalName())) continue;
        var loc = e.getElementsByTagNameNS("*", "loc");
        if (loc.getLength() != 1) throw new IOException("Each entry requires one location");
        locations.add(loc.item(0).getTextContent().trim());
        if (locations.size() > 2000) throw new IOException("URL limit");
      }
    return new Parsed(root.equals("sitemapindex"), locations);
  }

  public Sitemap inspect(String origin, Robots robots, Function<String, SafeFetcher.Result> fetch) {
    record Pending(String url, int depth, String source) {}
    var queue = new ArrayDeque<Pending>();
    for (String s : robots.sitemaps) queue.add(new Pending(s, 0, "robots.txt"));
    queue.add(new Pending(origin + "/sitemap.xml", 0, "conventional"));
    Set<String> seen = new LinkedHashSet<>(), urls = new LinkedHashSet<>();
    List<Map<String, Object>> files = new ArrayList<>();
    List<String> problems = new ArrayList<>();
    boolean complete = true;
    while (!queue.isEmpty() && seen.size() < 8) {
      Pending p = queue.remove();
      String url = Urls.resolve(origin + "/", p.url());
      if (url == null || !Urls.sameOrigin(origin, url)) {
        problems.add("Malformed or cross-origin sitemap location was not fetched.");
        continue;
      }
      if (!seen.add(url)) continue;
      if (p.depth() > 2) {
        complete = false;
        problems.add("Sitemap nesting limit reached.");
        continue;
      }
      var r = fetch.apply(url);
      String state = r.classification();
      int count = 0;
      if (r.ok() && !r.truncated())
        try {
          Parsed parsed = parse(r.body());
          count = parsed.locations.size();
          for (String value : parsed.locations) {
            String resolved = Urls.resolve(url, value);
            if (resolved == null
                || !value.startsWith("http")
                || !Urls.sameOrigin(origin, resolved)) {
              problems.add("Malformed, relative or inconsistent sitemap entry.");
              continue;
            }
            if (parsed.index()) queue.add(new Pending(resolved, p.depth() + 1, "index"));
            else {
              urls.add(resolved);
              if (urls.size() >= 2000) {
                complete = false;
                break;
              }
            }
          }
          state = parsed.index() ? "PARSED_INDEX" : "PARSED_URLSET";
        } catch (Exception e) {
          state = "PARSE_FAILED";
          complete = false;
          problems.add("A sitemap could not be parsed safely.");
        }
      else if (!(r.status() != null && (r.status() == 404 || r.status() == 410))) {
        complete = false;
      }
      files.add(
          Map.of(
              "url",
              url,
              "source",
              p.source(),
              "status",
              state,
              "entries",
              count,
              "httpStatus",
              r.status() == null ? 0 : r.status()));
      if (urls.size() >= 2000) break;
    }
    if (!queue.isEmpty()) complete = false;
    return new Sitemap(urls, files, problems, complete);
  }
}
