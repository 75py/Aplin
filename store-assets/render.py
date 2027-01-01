#!/usr/bin/env python3
"""Draws the screenshots for Google Play into metadata-play/<language>/images/phoneScreenshots/. See README.md."""
import os
import pathlib

from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(__file__).resolve().parent
# Headline, frame, capture in screens/<language>/, ring
PICTURES = {
    "ja-JP": [
        ("アプリを\n種類別に一覧表示", "phone", "home", None),
        ("無効にできる\n可能性があるアプリ", "phone", "disableable", None),
        ("アプリ名と\nパッケージ名で検索", "phone", "search", None),
        ("バージョンと\nインストール日時", "phone", "items", None),
    ],
    "en-US": [
        ("Apps listed\nby type", "phone", "home", None),
        ("Apps that\nmay be disabled", "phone", "disableable", None),
        ("Search by app\nor package name", "phone", "search", None),
        ("Version and\ninstall date", "phone", "items", None),
    ],
}


def main():
    with sync_playwright() as playwright:
        # CHROMIUM: a browser that is already there, instead of the one from "playwright install"
        browser = playwright.chromium.launch(executable_path=os.environ.get("CHROMIUM"))
        page = browser.new_page(viewport={"width": 1080, "height": 1920})
        for language, pictures in PICTURES.items():
            output = ROOT.parent / "metadata-play" / language / "images/phoneScreenshots"
            output.mkdir(parents=True, exist_ok=True)
            for number, (title, kind, screen, ring) in enumerate(pictures, 1):
                page.goto((ROOT / "template.html").as_uri())
                page.evaluate("show", {
                    "lang": language, "title": title, "kind": kind, "ring": ring,
                    "source": (ROOT / "screens" / language / f"{screen}.png").as_uri(),
                })
                page.screenshot(path=output / f"{number}.png")
        browser.close()


main()
