package dev.henrique.collectorwebscrapper;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class Cli {
  private Cli() {}
  public static int run(String[] args) throws Exception {
    if (args.length < 4 || (args.length - 2) % 2 != 0 || !args[0].equals("parse")) {
      System.err.println("Usage: mvn exec:java -Dexec.mainClass=dev.henrique.collectorwebscrapper.Main -Dexec.args='parse <source> <source-page-url> <html-file> [<source-page-url> <html-file> ...]'");
      return 2;
    }
    List<CollectedEnvelope> parsed = new ArrayList<>();
    for (int i = 2; i < args.length; i += 2) {
      parsed.add(SourceParser.parse(args[1], args[i], readBounded(Path.of(args[i + 1]))));
    }
    var mapper = new ObjectMapper();
    var out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
    for (var envelope : EnvelopeBatch.deduplicate(parsed)) {
      out.println(mapper.writeValueAsString(envelope));
    }
    return 0;
  }
  // Lê no máximo teto+1 bytes: arquivo gigante não estoura a memória antes
  // de o SourceParser rejeitar pelo tamanho.
  private static String readBounded(Path path) throws Exception {
    try (var input = Files.newInputStream(path)) {
      return new String(input.readNBytes(SourceAccessPolicy.MAX_RESPONSE_BYTES + 1),
          StandardCharsets.UTF_8);
    }
  }
}
