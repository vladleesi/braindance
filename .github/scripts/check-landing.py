#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Check the static landing site in landing/ without builds or network access."""

from html import unescape
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ElementTree


ROOT = Path(__file__).resolve().parents[2]
SITE = ROOT / "landing"
REQUIRED_FILES = [
    "index.html", "404.html", "robots.txt", "sitemap.xml", "favicon.svg", "favicon.ico", "favicon-32.png",
    "apple-touch-icon.png", "og-image.png",
]
LOCAL_REFERENCE = re.compile(r'(?:href|src)="(/[^"#?]*)"|url\((/[^)]+)\)')
IMAGE_TAG = re.compile(r"<img\b[^>]*>")
JSON_LD = re.compile(r'<script type="application/ld\+json">(.*?)</script>', re.S)
FAQ_ITEM = re.compile(r"<details[^>]*><summary>(.*?)</summary><p>(.*?)</p></details>", re.S)
ID_ATTRIBUTE = re.compile(r'\sid="([^"]+)"')
IN_PAGE_ANCHOR = re.compile(r'\shref="#([^"]+)"')
EXTERNAL_BLANK_LINK = re.compile(r'<a\b[^>]*\btarget="_blank"[^>]*>')
VOID_ELEMENTS = {"area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr"}
OPTIONAL_END_TAGS = {"li", "p", "dt", "dd", "tr", "td", "th", "thead", "tbody", "tfoot", "option"}


class TagBalance(HTMLParser):
    """Collects unclosed and stray tags: a missing </div> silently nests the rest of the page inside it."""

    def __init__(self) -> None:
        super().__init__()
        self.open: list[tuple[str, int]] = []
        self.problems: list[str] = []

    def handle_starttag(self, tag: str, attrs: list) -> None:
        if tag not in VOID_ELEMENTS:
            self.open.append((tag, self.getpos()[0]))

    def handle_endtag(self, tag: str) -> None:
        if tag in VOID_ELEMENTS:
            return
        names = [name for name, _ in self.open]
        if tag not in names:
            self.problems.append(f"stray </{tag}> on line {self.getpos()[0]}")
            return
        while self.open[-1][0] != tag:
            name, line = self.open.pop()
            if name not in OPTIONAL_END_TAGS:
                self.problems.append(f"<{name}> from line {line} is not closed before </{tag}> on line {self.getpos()[0]}")
        self.open.pop()

    def finish(self) -> list[str]:
        self.close()
        unclosed = [f"<{name}> from line {line} is never closed" for name, line in self.open if name not in OPTIONAL_END_TAGS]
        return self.problems + unclosed


def visible_text(fragment: str) -> str:
    """The text a visitor reads: tags removed, entities decoded."""
    return unescape(re.sub(r"<[^>]+>", "", fragment))


def check_page(page: Path, errors: list[str]) -> None:
    """Checks metadata, local references, image alt text, and structured data of one HTML page."""
    html = page.read_text(encoding="utf-8")
    name = str(page.relative_to(SITE))
    if "<title>" not in html:
        errors.append(f"{name} needs a <title>")
    for match in LOCAL_REFERENCE.finditer(html):
        reference = match.group(1) or match.group(2)
        relative = reference.lstrip("/")
        if reference != "/" and not (SITE / relative).exists():
            errors.append(f"{name}: broken local reference {reference}")
    for tag in IMAGE_TAG.findall(html):
        if " alt=" not in tag:
            errors.append(f"{name}: image without alt text: {tag[:80]}")
        if " width=" not in tag or " height=" not in tag:
            errors.append(f"{name}: image without width and height, so the page shifts as it loads: {tag[:80]}")
    for block in JSON_LD.findall(html):
        try:
            data = json.loads(block)
        except json.JSONDecodeError as error:
            errors.append(f"{name}: invalid JSON-LD: {error}")
            continue
        check_faq(name, html, data, errors)
    balance = TagBalance()
    balance.feed(html)
    errors.extend(f"{name}: {problem}" for problem in balance.finish())
    if len(re.findall(r"<h1\b", html)) != 1:
        errors.append(f"{name} needs exactly one <h1>")
    ids = ID_ATTRIBUTE.findall(html)
    for duplicate in sorted({value for value in ids if ids.count(value) > 1}):
        errors.append(f'{name}: duplicate id "{duplicate}"')
    for anchor in IN_PAGE_ANCHOR.findall(html):
        if anchor not in ids:
            errors.append(f'{name}: link to a section that does not exist: #{anchor}')
    for tag in EXTERNAL_BLANK_LINK.findall(html):
        if "noopener" not in tag:
            errors.append(f"{name}: a link that opens a new tab needs rel=noopener: {tag[:80]}")


def check_faq(name: str, html: str, data: dict, errors: list[str]) -> None:
    """The FAQ in the structured data must read exactly like the visible FAQ."""
    questions = [node for node in data.get("@graph", []) if node.get("@type") == "FAQPage"]
    if not questions:
        return
    structured = [
        (item["name"], item["acceptedAnswer"]["text"]) for item in questions[0].get("mainEntity", [])
    ]
    visible = [(visible_text(question), visible_text(answer)) for question, answer in FAQ_ITEM.findall(html)]
    if structured != visible:
        errors.append(f"{name}: the FAQ in the structured data differs from the FAQ on the page")


def check_roadmap(errors: list[str]) -> None:
    """The roadmap marks one milestone as the current one."""
    home = (SITE / "index.html").read_text(encoding="utf-8")
    current = len(re.findall(r'<li class="now">', home))
    if current != 1:
        errors.append(f'index.html: the roadmap needs exactly one <li class="now">, found {current}')


def check_sitemap(errors: list[str]) -> None:
    """Every sitemap address is a page of this site with a valid date, and no noindex page is listed."""
    namespace = {"sm": "http://www.sitemaps.org/schemas/sitemap/0.9"}
    for url in ElementTree.parse(SITE / "sitemap.xml").getroot().findall("sm:url", namespace):
        location = url.findtext("sm:loc", default="", namespaces=namespace)
        modified = url.findtext("sm:lastmod", default="", namespaces=namespace)
        path = location.removeprefix("https://braindancegg.com/")
        page = SITE / path / "index.html" if path == "" or path.endswith("/") else SITE / path
        if not location.startswith("https://braindancegg.com/") or not page.is_file():
            errors.append(f"sitemap.xml: {location} is not a page of this site")
        elif 'content="noindex"' in page.read_text(encoding="utf-8"):
            errors.append(f"sitemap.xml: {location} is noindex and must not be listed")
        if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", modified):
            errors.append(f"sitemap.xml: {location} needs a lastmod date like 2026-12-05")


def main() -> int:
    errors: list[str] = []
    for file_name in REQUIRED_FILES:
        if not (SITE / file_name).is_file():
            errors.append(f"missing file: landing/{file_name}")
    if not errors:
        home = (SITE / "index.html").read_text(encoding="utf-8")
        if 'name="description"' not in home or 'rel="canonical"' not in home:
            errors.append("index.html needs a meta description and a canonical link")
        for page in sorted(SITE.rglob("*.html")):
            check_page(page, errors)
        check_roadmap(errors)
        try:
            check_sitemap(errors)
        except ElementTree.ParseError as error:
            errors.append(f"sitemap.xml is not valid XML: {error}")
    if errors:
        print("\n".join(f"FAIL {error}" for error in errors))
        return 1
    print("Landing site checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
