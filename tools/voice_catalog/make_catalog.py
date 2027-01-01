#!/usr/bin/env python3
"""Builds app/src/main/assets/voice/catalog.json: the voice typing languages the app can download.

Each language names the model file that holds it; several languages can share a file. Every file is listed with the
size and SHA-256 of its packed (.gz) form at one fixed revision of the TinyASR repository on Hugging Face, so the app
downloads exactly these bytes and refuses anything else.

Usage: make_catalog.py <languages.json> [revision]
languages.json is the list of {"code", "label", "file"} the TinyASR web demo offers (models.json of the TinyASR web
app built alongside this project has it under "languages").
"""
import json
import sys
import urllib.request
from pathlib import Path

REPOSITORY = "TelegramMessenger/TinyASR"
DEFAULT_REVISION = "0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239"


def main():
    languages = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))["languages"]
    revision = sys.argv[2] if len(sys.argv) > 2 else DEFAULT_REVISION
    with urllib.request.urlopen(f"https://huggingface.co/api/models/{REPOSITORY}/tree/{revision}/models") as response:
        tree = json.load(response)
    published = {entry["path"].removeprefix("models/"): entry["lfs"] for entry in tree if "lfs" in entry}

    files = {}
    for language in languages:
        packed = published[language["file"] + ".gz"]
        files[language["file"]] = {"bytes": packed["size"], "sha256": packed["oid"]}
    catalog = {
        "source": f"https://huggingface.co/{REPOSITORY}/resolve/{revision}/models/",
        "files": dict(sorted(files.items())),
        "languages": [{"code": l["code"], "label": l["label"], "file": l["file"]} for l in languages],
    }
    target = Path(__file__).resolve().parents[2] / "app/src/main/assets/voice/catalog.json"
    target.write_text(json.dumps(catalog, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{len(catalog['languages'])} languages in {len(files)} files -> {target}")


if __name__ == "__main__":
    main()
