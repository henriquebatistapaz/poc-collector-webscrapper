package dev.henrique.collectorwebscrapper;

public final class Main {
  private Main() {}
  public static int run(String[] args) throws Exception {
    return Cli.run(args);
  }
  public static void main(String[] args) throws Exception {
    int code = run(args);
    if (code != 0) System.exit(code);
  }
}
