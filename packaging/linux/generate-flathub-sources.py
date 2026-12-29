#!/usr/bin/env python3
"""Generate an offline Flatpak `maven-sources.json` manifest from a local Maven repository.

Run after `mvn -Dmaven.repo.local=/tmp/m2-lfz dependency:go-offline package` on Linux x86_64
so every JAR, POM, and JavaFX Linux classifier artifact is recorded with its SHA-256 hash.
"""

from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
from typing import Iterable

IGNORED_NAMES = {
    "_remote.repositories",
    "resolver-status.properties",
    "maven-metadata-local.xml",
}
IGNORED_SUFFIXES = (
    ".lastUpdated",
    ".sha1",
    ".md5",
    ".asc",
)


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def iter_artifacts(repo_dir: Path) -> Iterable[Path]:
    for path in sorted(repo_dir.rglob("*")):
        if not path.is_file():
            continue
        name = path.name
        if name in IGNORED_NAMES or name.endswith(IGNORED_SUFFIXES):
            continue
        if name.startswith("maven-metadata-") and name.endswith(".xml"):
            continue
        yield path


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate Flatpak offline maven-sources.json")
    parser.add_argument(
        "--m2-repo",
        type=Path,
        default=Path.home() / ".m2" / "repository",
        help="Path to the populated Maven repository",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("packaging/linux/maven-sources.json"),
        help="Destination JSON file",
    )
    parser.add_argument(
        "--repo-base-url",
        default="https://repo1.maven.org/maven2",
        help="Upstream Maven repository base URL",
    )
    parser.add_argument(
        "--dest-prefix",
        default="maven-repo",
        help="Target directory inside the Flatpak build workspace",
    )
    args = parser.parse_args()

    repo_dir = args.m2_repo.resolve()
    if not repo_dir.is_dir():
        raise SystemExit(f"Maven repository not found: {repo_dir}")

    base_url = args.repo_base_url.rstrip("/")
    sources = []
    for artifact in iter_artifacts(repo_dir):
        rel = artifact.relative_to(repo_dir).as_posix()
        sources.append(
            {
                "type": "file",
                "url": f"{base_url}/{rel}",
                "sha256": sha256_file(artifact),
                "dest": f"{args.dest_prefix}/{artifact.parent.relative_to(repo_dir).as_posix()}",
                "dest-filename": artifact.name,
            }
        )

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(sources, indent=2) + "\n", encoding="utf-8")
    print(f"Wrote {len(sources)} Maven artifacts to {args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
