from pathlib import Path
import runpy
import sys

import pytest

from scraper_python.main import _read_bounded, main
from scraper_python.parser import parse_page
from scraper_python.policy import (
    FetchStatus, RobotsRules, classify, detail_pages, same_origin_redirect,
    validate_response_size,
)
from scraper_python.safety import (
    validate_output_url, validate_resolved_addresses, validate_source_page_url,
)

FIXTURES = Path(__file__).parents[2] / "contracts" / "fixtures"
HN_URL = "https://news.ycombinator.com/item?id=123"
WP_URL = "https://wordpress.org/news/2026/11/exemplo/"


def test_cli_rejects_mismatched_url_and_input_counts(monkeypatch, capsys):
    monkeypatch.setattr(sys, "argv", [
        "webscrapper", "--source", "wordpress-news",
        "--url", WP_URL, "--url", WP_URL,
        "--input", str(FIXTURES / "wordpress-news-item.html"),
    ])
    with pytest.raises(SystemExit) as excinfo:
        main()
    assert excinfo.value.code == 2
    assert "cada --url" in capsys.readouterr().err


def test_cli_reports_parse_failure_without_traceback(tmp_path, monkeypatch, capsys):
    bad = tmp_path / "bad.html"
    bad.write_text("<html></html>")
    monkeypatch.setattr(sys, "argv", [
        "webscrapper", "--source", "wordpress-news",
        "--url", WP_URL, "--input", str(bad),
    ])
    assert main() == 2
    assert "parse failed: ValueError" in capsys.readouterr().err


def test_module_entrypoint_emits_jsonl(monkeypatch, capsys):
    monkeypatch.setattr(sys, "argv", [
        "webscrapper", "--source", "wordpress-news",
        "--url", WP_URL, "--input", str(FIXTURES / "wordpress-news-item.html"),
    ])
    with pytest.raises(SystemExit) as excinfo:
        runpy.run_module("scraper_python.main", run_name="__main__")
    assert excinfo.value.code == 0
    assert '"externalId":"21967"' in capsys.readouterr().out


def test_hacker_news_missing_markup_title_and_link():
    with pytest.raises(ValueError, match="markup not found"):
        parse_page("hacker-news", HN_URL, "<html></html>")
    no_title = ("<table><tr class='athing' id='1'><td>"
                "<span class='titleline'><a href='https://e.com'> </a></span>"
                "</td></tr></table>")
    with pytest.raises(ValueError, match="title/link missing"):
        parse_page("hacker-news", HN_URL, no_title)
    no_link = ("<table><tr class='athing' id='1'><td>"
               "<span class='titleline'><a>Title</a></span>"
               "</td></tr></table>")
    with pytest.raises(ValueError, match="title/link missing"):
        parse_page("hacker-news", HN_URL, no_link)


def test_hacker_news_fingerprint_with_and_without_date():
    with_date = ("<table><tr class='athing' id='abc'><td>"
                 "<span class='titleline'><a href='https://e.com/s'>Story</a></span>"
                 "</td></tr></table>"
                 "<span class='age' title='2026-11-12T12:30:00Z'>1h</span>"
                 "<a class='hnuser'>autor</a>")
    envelope = parse_page("hacker-news", HN_URL, with_date)
    assert envelope.item.external_id.startswith("fingerprint:v1:")
    assert envelope.item.published_at is not None

    without_date = with_date.replace(
        "<span class='age' title='2026-11-12T12:30:00Z'>1h</span>", "")
    envelope = parse_page("hacker-news", HN_URL, without_date)
    assert envelope.item.external_id.startswith("fingerprint:v1:")
    assert envelope.item.published_at is None


def test_hacker_news_native_id_without_date_has_no_published_at():
    html = ("<table><tr class='athing submission' id='42'><td>"
            "<span class='titleline'><a href='https://e.com/s'>Story</a></span>"
            "</td></tr></table>")
    envelope = parse_page("hacker-news", HN_URL, html)
    assert envelope.item.external_id == "42"
    assert envelope.item.published_at is None


def test_wordpress_missing_article_title_and_content():
    with pytest.raises(ValueError, match="article markup not found"):
        parse_page("wordpress-news", WP_URL, "<html></html>")
    no_title = "<article class='post'><div class='entry-content'>Body</div></article>"
    with pytest.raises(ValueError, match="title/content missing"):
        parse_page("wordpress-news", WP_URL, no_title)
    no_content = "<article class='post'><h1 class='entry-title'>T</h1></article>"
    with pytest.raises(ValueError, match="title/content missing"):
        parse_page("wordpress-news", WP_URL, no_content)


def test_wordpress_fingerprint_without_date_or_native_id():
    html = ("<article class='post'><h1 class='entry-title'>Titulo</h1>"
            "<div class='entry-content'>Body</div></article>")
    envelope = parse_page("wordpress-news", WP_URL, html)
    assert envelope.item.external_id.startswith("fingerprint:v1:")
    assert envelope.item.published_at is None


def test_unknown_source_rejected_by_allowlist():
    with pytest.raises(ValueError, match="allowlist"):
        parse_page("desconhecida", WP_URL, "<html></html>")


def test_robots_rules_ignore_other_agents_and_bad_lines():
    rules = RobotsRules.parse(
        "linha sem dois pontos\n"
        "User-agent: googlebot\n"
        "Disallow: /so-google\n"
        "Crawl-delay: 9\n"
        "User-agent: *\n"
        "Disallow:\n"
        "Disallow: /privado\n"
        "Crawl-delay: nao-e-numero\n"
        "Outra-diretiva: valor\n"
    )
    assert rules.allows("/so-google")
    assert not rules.allows("/privado/pagina")
    assert rules.crawl_delay_seconds == 0
    fractional = RobotsRules.parse("User-agent: *\nCrawl-delay: 1.2\n")
    assert fractional.crawl_delay_seconds == 2


def test_policy_limits_redirect_and_classification_edges():
    assert detail_pages(["a", "b"], configured_limit=-3) == []
    assert detail_pages(["a", "b"], configured_limit=1) == ["a"]
    assert detail_pages([str(i) for i in range(9)], configured_limit=99) == ["0", "1", "2", "3", "4"]
    validate_response_size(0)
    with pytest.raises(ValueError):
        validate_response_size(-1)
    assert same_origin_redirect("hacker-news", HN_URL, HN_URL + "&x=1")
    with pytest.raises(ValueError):
        same_origin_redirect("hacker-news", HN_URL, "https://evil.example/item?id=1")
    assert classify(204) == FetchStatus.OK
    assert classify(404) == FetchStatus.INVALID_RESPONSE
    assert classify(301) == FetchStatus.INVALID_RESPONSE
    assert classify(500) == FetchStatus.UPSTREAM_ERROR


@pytest.mark.parametrize("url", ["", "https:///sem-host", "https://user@example.com/"])
def test_output_url_rejects_empty_hostless_and_userinfo(url):
    with pytest.raises(ValueError):
        validate_output_url(url)


def test_source_page_url_scheme_port_and_allowlist_edges():
    assert validate_source_page_url("hacker-news", "https://news.ycombinator.com:443/item?id=1")
    with pytest.raises(ValueError, match="HTTPS"):
        validate_source_page_url("hacker-news", "http://news.ycombinator.com/item?id=1")
    with pytest.raises(ValueError, match="HTTPS"):
        validate_source_page_url("hacker-news", "https://news.ycombinator.com:8443/item?id=1")
    with pytest.raises(ValueError, match="allowlist"):
        validate_source_page_url("hacker-news", "https://news.ycombinator.com/outro")
    with pytest.raises(ValueError, match="allowlist"):
        validate_source_page_url("hacker-news", "https://outro.example/item")
    with pytest.raises(ValueError, match="allowlist"):
        validate_source_page_url("wordpress-news", "https://wordpress.org/outro/")
    with pytest.raises(ValueError, match="allowlist"):
        validate_source_page_url("wordpress-news", "https://outro.example/news/1")
    with pytest.raises(ValueError, match="allowlist"):
        validate_source_page_url("desconhecida", WP_URL)


def test_resolved_addresses_empty_public_and_non_public():
    with pytest.raises(ValueError, match="não resolveu"):
        validate_resolved_addresses(set())
    validate_resolved_addresses({"8.8.8.8"})
    validate_resolved_addresses({"2606:4700:4700::1111"})
    for address in ["0.0.0.0", "224.0.0.1", "240.0.0.1", "192.168.0.1", "::1"]:
        with pytest.raises(ValueError, match="não é público"):
            validate_resolved_addresses({address})


def test_read_bounded_rejects_oversized_file_without_loading_it_all(tmp_path):
    big = tmp_path / "big.html"
    big.write_bytes(b"x" * 2_000_001)
    with pytest.raises(ValueError, match="size limit"):
        _read_bounded(big)
    small = tmp_path / "small.html"
    small.write_text("<html>ok</html>", encoding="utf-8")
    assert _read_bounded(small) == "<html>ok</html>"
