"""Optional read-only Spanish evidence for one existing Minecraft profile."""
import argparse
import json
from pathlib import Path
from uuid import UUID


def _local(path):
    if (not path.is_absolute() or str(path).startswith(("\\\\", "//"))
            or path.resolve(strict=True) != path):
        raise ValueError("Expected a direct local path")
    return path


def _read(path, limit):
    if not _local(path).is_file():
        raise ValueError("Expected a regular file")
    with path.open("rb") as source:
        raw = source.read(limit + 1)
    if len(raw) > limit:
        raise ValueError("File too large")
    data = json.loads(raw.decode("utf-8"))
    if not isinstance(data, dict):
        raise ValueError("Expected JSON object")
    return data


def _spanish(root):
    topics = _read(root / "state" / "state.json", 8 * 1024 * 1024)["topics"]
    if not isinstance(topics, dict):
        raise ValueError("Invalid topics")
    for topic in topics.values():
        if not isinstance(topic, dict):
            continue
        title = topic.get("title")
        if isinstance(title, str) and title.strip().casefold() in ("spanish", "español", "espanol"):
            yield topic


def _config(profile):
    if str(UUID(profile.name)) != profile.name or not _local(profile).is_dir():
        raise ValueError("Expected an existing Minecraft profile")
    return profile.with_suffix(".lfl-link.json")


def _target(config):
    data = _read(config, 4096)
    if data.get("format") != "antonio-link-v1":
        raise ValueError("Unrecognized link")
    return Path(data["root"])


def configure(profile, root):
    config = _config(profile)
    if root is None:
        _target(config)
        config.unlink()
        return
    if root == profile or not any(_spanish(root)):
        raise ValueError("Expected a separate Spanish profile")
    data = json.dumps(dict(format="antonio-link-v1", root=str(root)))
    if len(data) > 4096:
        raise ValueError("Path too long")
    with config.open("x", encoding="utf-8") as out:
        out.write(data)


def evidence(profile, key):
    """Only the last three outcomes for this exact Spanish objective may leave."""
    try:
        root = _target(_config(profile))
        results = []
        for topic in _spanish(root):
            attempts = topic.get("attempts")
            if not isinstance(attempts, list):
                continue
            for item in attempts:
                if not isinstance(item, dict) or item.get("node") != key:
                    continue
                result = item.get("result")
                if result in ("pass", "fail", "partial", "unknown"):
                    results.append(dict(result=result, independent=item.get("independent") is True))
        return results[-3:]
    except (OSError, ValueError, KeyError, TypeError, RuntimeError):
        return []


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("minecraft_profile", type=Path)
    choice = parser.add_mutually_exclusive_group(required=True)
    choice.add_argument("lfl_root", type=Path, nargs="?")
    choice.add_argument("--unlink", action="store_true")
    args = parser.parse_args()
    try:
        configure(args.minecraft_profile.absolute(), None if args.unlink else args.lfl_root.absolute())
    except FileExistsError:
        parser.error("This profile already has a link. Use --unlink before changing it.")
    except (OSError, ValueError, KeyError, TypeError, RuntimeError):
        parser.error("Check local profile folders, link and Spanish topic.")
    print("Unlinked." if args.unlink else "Linked read-only. Matching Spanish outcomes may be sent to Codex.")
