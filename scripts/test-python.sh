#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root/scraper-python"
"$root/scraper-python/.venv/bin/python" -m coverage run -m pytest -q tests
exec "$root/scraper-python/.venv/bin/python" -m coverage report
