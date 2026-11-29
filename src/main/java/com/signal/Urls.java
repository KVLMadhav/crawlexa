package com.signal;

import java.net.*;
import java.util.*;

public final class Urls {
  private Urls() {}

  public static URI publicUri(String input) {
    if (input == null || input.length() > 2048 || input.chars().anyMatch(Character::isISOControl))
      throw Failure.invalid("Use a public http:// or https:// URL, up to 2,048 characters.");
    try {
      URI u = new URI(input.trim());
      String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
      if (!Set.of("http", "https").contains(scheme)
          || u.getHost() == null
          || u.getRawUserInfo() != null
          || u.getHost().endsWith(".")
          || u.getHost().contains("%"))
        throw Failure.invalid("Use a public URL without credentials.");
      int port = u.getPort();
      if (port != -1 && port != (scheme.equals("https") ? 443 : 80))
        throw Failure.invalid("Only standard HTTP and HTTPS ports are allowed.");
      String host = u.getHost().toLowerCase(Locale.ROOT);
      String path = u.getRawPath();
      if (path == null || path.isEmpty()) path = "/";
      return new URI(
              scheme + "://" + host + path + (u.getRawQuery() == null ? "" : "?" + u.getRawQuery()))
          .normalize();
    } catch (URISyntaxException e) {
      throw Failure.invalid("The website URL is malformed.");
    }
  }

  public static String resolve(String base, String href) {
    try {
      return publicUri(URI.create(base).resolve(href.trim()).toString()).toASCIIString();
    } catch (IllegalArgumentException | Failure e) {
      return null;
    }
  }

  public static String origin(String value) {
    URI u = publicUri(value);
    return u.getScheme() + "://" + u.getRawAuthority();
  }

  public static boolean sameOrigin(String a, String b) {
    return origin(a).equals(origin(b));
  }

  public static boolean publicAddress(InetAddress address) {
    if (address.isAnyLocalAddress()
        || address.isLoopbackAddress()
        || address.isLinkLocalAddress()
        || address.isSiteLocalAddress()
        || address.isMulticastAddress()) return false;
    byte[] b = address.getAddress();
    if (b.length == 4) {
      int a = b[0] & 255, c = b[1] & 255, d = b[2] & 255;
      return !(a == 0
          || a == 10
          || a == 127
          || a >= 224
          || (a == 100 && c >= 64 && c <= 127)
          || (a == 169 && c == 254)
          || (a == 172 && c >= 16 && c <= 31)
          || (a == 192 && (c == 168 || c == 0 || (c == 88 && d == 99)))
          || (a == 198 && (c == 18 || c == 19 || c == 51 && d == 100))
          || (a == 203 && c == 0 && d == 113));
    }
    // Only global unicast 2000::/3, excluding transition/documentation/special allocations.
    return (b[0] & 0xe0) == 0x20
        && !((b[0] & 255) == 0x20
            && ((b[1] & 255) == 0x02
                || (b[1] & 255) == 0x01
                    && ((b[2] & 255) < 2 || (b[2] & 255) == 0x0d && (b[3] & 255) == 0xb8)));
  }

  public static void checkDns(String host) throws UnknownHostException {
    for (InetAddress ip : InetAddress.getAllByName(host))
      if (!publicAddress(ip))
        throw new Failure(
            "UNSAFE_DESTINATION",
            "Private, reserved or metadata destinations are blocked.",
            422,
            false);
  }
}
