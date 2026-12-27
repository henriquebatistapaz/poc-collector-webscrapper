package dev.henrique.collectorwebscrapper;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class Cobertura100Test {

  private static byte[] ip(int... parts) {
    byte[] out = new byte[parts.length];
    for (int i = 0; i < parts.length; i++) out[i] = (byte) parts[i];
    return out;
  }

  @Test
  void reservedV4MatrixCoversEveryRangeBoundary() {
    // comprimento errado não é IPv4 reservado
    assertFalse(UrlSafety.isReservedV4(ip(1, 2)));
    assertFalse(UrlSafety.isReservedV4(new byte[16]));
    // primeiros octetos reservados
    assertTrue(UrlSafety.isReservedV4(ip(0, 1, 2, 3)));
    assertTrue(UrlSafety.isReservedV4(ip(10, 0, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(127, 0, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(224, 0, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(255, 255, 255, 255)));
    // 100.64.0.0/10 (CGNAT)
    assertTrue(UrlSafety.isReservedV4(ip(100, 64, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(100, 127, 0, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(100, 63, 0, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(100, 128, 0, 1)));
    // 169.254.0.0/16 (link-local)
    assertTrue(UrlSafety.isReservedV4(ip(169, 254, 1, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(169, 1, 1, 1)));
    // 172.16.0.0/12
    assertTrue(UrlSafety.isReservedV4(ip(172, 16, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(172, 31, 0, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(172, 15, 0, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(172, 32, 0, 1)));
    // 192.0.0.0/24, 192.88.99.0/24 e 192.168.0.0/16
    assertTrue(UrlSafety.isReservedV4(ip(192, 0, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(192, 0, 2, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(192, 88, 99, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(192, 168, 1, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(192, 88, 1, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(192, 1, 1, 1)));
    // 198.18.0.0/15 e 198.51.100.0/24
    assertTrue(UrlSafety.isReservedV4(ip(198, 18, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(198, 19, 0, 1)));
    assertTrue(UrlSafety.isReservedV4(ip(198, 51, 100, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(198, 51, 1, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(198, 20, 0, 1)));
    // 203.0.113.0/24
    assertTrue(UrlSafety.isReservedV4(ip(203, 0, 113, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(203, 0, 1, 1)));
    assertFalse(UrlSafety.isReservedV4(ip(203, 1, 113, 1)));
    // público comum
    assertFalse(UrlSafety.isReservedV4(ip(8, 8, 8, 8)));
    assertFalse(UrlSafety.isReservedV4(ip(223, 255, 255, 255)));
  }

  @Test
  void reservedV6MatrixCoversUniqueLocalAndDocumentation() {
    assertFalse(UrlSafety.isReservedV6(ip(1, 2)));
    assertTrue(UrlSafety.isReservedV6(ip(0xfc, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
    assertTrue(UrlSafety.isReservedV6(ip(0xfd, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
    assertTrue(UrlSafety.isReservedV6(ip(0x20, 0x01, 0x0d, 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
    assertFalse(UrlSafety.isReservedV6(ip(0x20, 0x01, 0x0d, 0x01, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
    assertFalse(UrlSafety.isReservedV6(ip(0x20, 0x01, 0x0e, 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
    assertFalse(UrlSafety.isReservedV6(ip(0x20, 0x02, 0x0d, 0xb8, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
    assertFalse(UrlSafety.isReservedV6(ip(0x26, 0x06, 0x47, 0x00, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)));
  }

  @Test
  void publicLiteralAddressPassesResolvedValidationWithoutDns() {
    assertDoesNotThrow(() -> UrlSafety.validateResolvedAddress("8.8.8.8"));
    assertThrows(IllegalArgumentException.class, () -> UrlSafety.validateResolvedAddress("192.168.0.1"));
  }

  @Test
  void fingerprintFailsClearlyWhenAlgorithmIsUnavailable() {
    var error = assertThrows(IllegalStateException.class, () ->
        Identity.fingerprint("s", "t", null, "a", "https://e.com/", "ALGORITMO-INEXISTENTE"));
    assertTrue(error.getMessage().contains("ALGORITMO-INEXISTENTE"));
  }

  @Test
  void invalidPublishedDatesAreRejectedInBothSources() {
    String hn = "<html><body><table><tr class='athing submission' id='123'><td>"
        + "<span class='titleline'><a href='https://e.com/story'>T</a></span></td></tr></table>"
        + "<span class='age' title='ontem'>1h</span></body></html>";
    assertThrows(IllegalArgumentException.class,
        () -> SourceParser.parse("hacker-news", "https://news.ycombinator.com/item?id=123", hn));
    String wp = "<article class='post post-9'><h1 class='entry-title'>T</h1>"
        + "<div class='entry-content'>Body</div><time datetime='ontem'>x</time></article>";
    assertThrows(IllegalArgumentException.class,
        () -> SourceParser.parse("wordpress-news", "https://wordpress.org/news/1", wp));
  }

  @Test
  void unknownSourceIsRejectedByAllowlistBeforeParsing() {
    assertThrows(IllegalArgumentException.class,
        () -> SourceParser.parse("desconhecida", "https://wordpress.org/news/1", "<html></html>"));
  }
}
