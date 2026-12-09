#!/usr/bin/env python3
"""Uploads the release JARs to Modrinth and CurseForge. Run by .github/workflows/release.yml (job "publish").

Environment:
  DIST                    folder with liveserverbrowser-<loader>-<version>+<minecraft>.jar files (default: dist)
  DRY_RUN                 "true": check projects, tokens and game versions, upload nothing
  PLATFORMS               "both" (default), "modrinth" or "curseforge"
  MODRINTH_PROJECT_ID     Modrinth project id or slug; Modrinth is skipped when empty
  MODRINTH_TOKEN          Modrinth personal access token (scopes: read projects, read and create versions)
  CURSEFORGE_PROJECT_ID   numeric CurseForge project id; CurseForge is skipped when empty
  CURSEFORGE_TOKEN        CurseForge upload API token
  MODRINTH_API, CURSEFORGE_API  only for tests (a local mock server)

One upload per folder in mod/versions/ (named <minecraft>-<loader>); its Minecraft versions come from the
publish_game_versions property.
Modrinth versions that already exist are skipped, so a failed run can be repeated. CurseForge offers no such
check: repeat a run for CurseForge only if none of its files went up (PLATFORMS=modrinth runs Modrinth alone).
Standard library only, so it runs on any runner and can be tested locally.
"""
import json
import os
import re
import sys
import urllib.error
import urllib.request
import uuid
from pathlib import Path

UA = "Nexuby/mcapitr-mod release script (https://github.com/Nexuby/mcapitr-mod)"
FABRIC_API_MODRINTH_ID = "P7dR8mSH"
# loader (node name suffix) -> name on Modrinth, name on CurseForge, required Fabric API?
LOADERS = {
    "fabric": ("fabric", "Fabric", True),
    "neoforge": ("neoforge", "NeoForge", False),
    "forge": ("forge", "Forge", False),
}


def prop(path, key):
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        if line.startswith(key + "="):
            return line[len(key) + 1:].strip()
    return ""


def modrinth_name(name):
    """Modrinth refuses version names over 64 characters (1.1.0 for 1.21.9-1.21.10 NeoForge was 65)."""
    return name if len(name) <= 64 else name.replace(" for Minecraft ", " for MC ")


def changelog_section(text, version):
    lines, found = [], False
    for line in text.splitlines():
        if line.startswith(f"## [{version}]"):
            found = True
            continue
        if found and line.startswith("## ["):
            break
        if found:
            lines.append(line)
    return "\n".join(lines).strip()


def request(method, url, headers, body=None, content_type=None):
    req = urllib.request.Request(url, data=body, method=method, headers={"User-Agent": UA, **headers})
    if content_type:
        req.add_header("Content-Type", content_type)
    try:
        with urllib.request.urlopen(req, timeout=120) as resp:
            raw = resp.read()
    except urllib.error.HTTPError as e:
        detail = e.read().decode("utf-8", "replace")[:500]
        raise SystemExit(f"{method} {url} -> HTTP {e.code}: {detail}")
    return json.loads(raw) if raw else None


def multipart(fields, file_field, file_path):
    boundary = uuid.uuid4().hex
    out = bytearray()
    for name, value in fields.items():
        out += f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n'.encode()
        out += value.encode("utf-8") + b"\r\n"
    out += (f'--{boundary}\r\nContent-Disposition: form-data; name="{file_field}"; filename="{file_path.name}"\r\n'
            f"Content-Type: application/java-archive\r\n\r\n").encode()
    out += file_path.read_bytes() + b"\r\n"
    out += f"--{boundary}--\r\n".encode()
    return bytes(out), f"multipart/form-data; boundary={boundary}"


def main():
    env = os.environ
    dist = Path(env.get("DIST", "dist"))
    dry_run = env.get("DRY_RUN", "false") == "true"
    platforms = env.get("PLATFORMS", "both") or "both"
    modrinth_api = env.get("MODRINTH_API", "https://api.modrinth.com/v2")
    curseforge_api = env.get("CURSEFORGE_API", "https://minecraft.curseforge.com/api")

    version = prop("gradle.properties", "mod_version")
    if not version:
        sys.exit("mod_version missing in gradle.properties")
    changelog_text = Path("CHANGELOG.md").read_text(encoding="utf-8")
    changelog = changelog_section(changelog_text, version)
    if not changelog:
        sys.exit(f"No CHANGELOG.md section for {version}")
    if f"## [{version}] - unreleased" in changelog_text and not dry_run:
        sys.exit(f"CHANGELOG.md still says {version} is unreleased")

    modrinth_id = env.get("MODRINTH_PROJECT_ID", "").strip() if platforms != "curseforge" else ""
    curseforge_id = env.get("CURSEFORGE_PROJECT_ID", "").strip() if platforms != "modrinth" else ""
    if platforms != "curseforge" and not modrinth_id:
        print("Modrinth: no project id, skipped")
    if platforms != "modrinth" and not curseforge_id:
        print("CurseForge: no project id, skipped")
    if modrinth_id and not env.get("MODRINTH_TOKEN"):
        sys.exit("MODRINTH_TOKEN is not set")
    if curseforge_id and not env.get("CURSEFORGE_TOKEN"):
        sys.exit("CURSEFORGE_TOKEN is not set")
    if curseforge_id and not curseforge_id.isdigit():
        sys.exit("CURSEFORGE_PROJECT_ID must be a number")

    mr_auth = {"Authorization": env.get("MODRINTH_TOKEN", "")}
    cf_auth = {"X-Api-Token": env.get("CURSEFORGE_TOKEN", "")}
    if modrinth_id:
        project = request("GET", f"{modrinth_api}/project/{modrinth_id}", mr_auth)
        print(f"Modrinth: project {project['slug']} ({project['id']}), status {project['status']}")
        existing = {v["version_number"] for v in request("GET", f"{modrinth_api}/project/{modrinth_id}/version", mr_auth)}
        known_versions = {t["version"] for t in request("GET", f"{modrinth_api}/tag/game_version", {})}
    if curseforge_id:
        cf_types = request("GET", f"{curseforge_api}/game/version-types", cf_auth)
        cf_versions = request("GET", f"{curseforge_api}/game/versions", cf_auth)
        print(f"CurseForge: token accepted, {len(cf_versions)} game versions")

    def cf_id(type_pattern, name):
        types = {t["id"] for t in cf_types if re.search(type_pattern, t["slug"])}
        for v in cf_versions:
            if v["name"] == name and v["gameVersionTypeID"] in types:
                return v["id"]
        return None

    failed = False
    for folder in sorted(Path("mod/versions").iterdir()):
        if not folder.is_dir():
            continue
        mc, _, loader = folder.name.rpartition("-")
        if loader not in LOADERS:
            sys.exit(f"{folder}: unknown loader '{loader}'")
        modrinth_loader, loader_name, needs_fabric_api = LOADERS[loader]
        props = folder / "gradle.properties"
        game_versions = [v for v in prop(props, "publish_game_versions").split(",") if v]
        java = prop(props, "java_version")
        if not game_versions:
            sys.exit(f"{props}: publish_game_versions missing")
        jar = dist / f"liveserverbrowser-{loader}-{version}+{mc}.jar"
        span = game_versions[0] if len(game_versions) == 1 else f"{game_versions[0]}–{game_versions[-1]}"
        name = f"Live Server Browser {version} for Minecraft {span} ({loader_name})"
        print(f"== {folder.name}: {name} {game_versions}, Java {java}")
        if not jar.is_file():
            if dry_run:
                print(f"   (no JAR in {dist}, dry run)")
            else:
                sys.exit(f"Missing {jar}")

        if modrinth_id:
            for v in game_versions:
                if v not in known_versions:
                    print(f"   Modrinth does not know Minecraft {v}", file=sys.stderr)
                    failed = True
            number = f"{version}+{mc}-{loader}"
            if number in existing:
                print(f"   Modrinth: {number} already exists, skipped")
            elif dry_run:
                print(f"   Modrinth: would upload {number}")
            else:
                data = {
                    "name": modrinth_name(name), "version_number": number, "changelog": changelog, "game_versions": game_versions,
                    "version_type": "release", "loaders": [modrinth_loader], "featured": False,
                    "project_id": modrinth_id,
                    "dependencies": ([{"project_id": FABRIC_API_MODRINTH_ID, "dependency_type": "required"}]
                                     if needs_fabric_api else []),
                    "file_parts": ["file"], "primary_file": "file",
                }
                body, ctype = multipart({"data": json.dumps(data)}, "file", jar)
                result = request("POST", f"{modrinth_api}/version", mr_auth, body, ctype)
                print(f"   Modrinth: uploaded {result['version_number']} ({result['id']})")

        if curseforge_id:
            ids = []
            for v in game_versions:
                found = cf_id(r"^minecraft-", v)
                if found is None:
                    print(f"   CurseForge does not know Minecraft {v}", file=sys.stderr)
                    failed = True
                else:
                    ids.append(found)
            for pattern, extra in ((r"^modloader$", loader_name), (r"^environment$", "Client"), (r"^java$", f"Java {java}")):
                found = cf_id(pattern, extra)
                if found is None:
                    print(f"   CurseForge: no game version '{extra}', left out")
                else:
                    ids.append(found)
            if dry_run:
                print(f"   CurseForge: would upload with game version ids {ids}")
            elif not failed:
                meta = {
                    "displayName": name, "changelog": changelog, "changelogType": "markdown", "releaseType": "release",
                    "gameVersions": ids,
                }
                if needs_fabric_api:
                    meta["relations"] = {"projects": [{"slug": "fabric-api", "type": "requiredDependency"}]}
                body, ctype = multipart({"metadata": json.dumps(meta)}, "file", jar)
                result = request("POST", f"{curseforge_api}/projects/{curseforge_id}/upload-file", cf_auth, body, ctype)
                print(f"   CurseForge: uploaded file {result['id']}")
    if failed:
        sys.exit("Some game versions are unknown to a platform; see above")


if __name__ == "__main__":
    main()
