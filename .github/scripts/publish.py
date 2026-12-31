"""Uploads a release's jar to Modrinth and CurseForge, byte for byte the file attached to the release.

usage: publish.py <check|upload> <tag> <both|modrinth|curseforge>

check   reads the release and asks both sites whether the upload would fit; changes nothing
upload  uploads. Modrinth is skipped if it already has the version with this same file.
"""
import hashlib, io, json, os, sys, urllib.error, urllib.request, uuid, zipfile

NAME = "Everything In Its Place"
MOD_ID = "everything-in-its-place"
GAME_VERSIONS = os.environ["GAME_VERSIONS"].split(",")
REPO = os.environ["GITHUB_REPOSITORY"]
AGENT = f"{REPO} publish workflow"
MODRINTH, MODRINTH_PROJECT = "https://api.modrinth.com", os.environ["MODRINTH_PROJECT"]
CURSEFORGE, CURSEFORGE_PROJECT = "https://minecraft.curseforge.com/api", os.environ.get("CURSEFORGE_PROJECT", "")


def call(method, url, headers, data=None):
    request = urllib.request.Request(url, data=data, method=method, headers={"User-Agent": AGENT, **headers})
    try:
        with urllib.request.urlopen(request, timeout=120) as answer:
            return answer.read()
    except urllib.error.HTTPError as error:
        sys.exit(f"Error: {method} {url.split('?')[0]}: HTTP {error.code} {error.read()[:500].decode(errors='replace')}")


def form(fields, name, jar):
    edge = uuid.uuid4().hex
    (part, metadata), = fields.items()
    body = (f'--{edge}\r\nContent-Disposition: form-data; name="{part}"\r\nContent-Type: application/json\r\n\r\n'
            f'{json.dumps(metadata)}\r\n--{edge}\r\nContent-Disposition: form-data; name="file"; filename="{name}"\r\n'
            "Content-Type: application/java-archive\r\n\r\n").encode() + jar + f"\r\n--{edge}--\r\n".encode()
    return body, {"Content-Type": f"multipart/form-data; boundary={edge}"}


def token(name):
    return os.environ.get(name) or sys.exit(f"Error: the repository secret {name} isn't set")


def modrinth(mode, version, notes, beta, name, jar):
    auth = {"Authorization": token("MODRINTH_TOKEN")}
    versions = json.loads(call("GET", f"{MODRINTH}/v2/project/{MODRINTH_PROJECT}/version", auth))
    for old in versions:
        if old["version_number"] == version:
            if old["files"][0]["hashes"]["sha512"] != hashlib.sha512(jar).hexdigest():
                sys.exit(f"Error: Modrinth already has a different {version}")
            print(f"Modrinth already has this {version}")
            return
    print(f"Modrinth doesn't have {version} yet")
    if mode != "upload":
        return
    data, kind = form({"data": {
        "project_id": MODRINTH_PROJECT, "name": f"{NAME} {version}", "version_number": version, "changelog": notes,
        "dependencies": [{"project_id": "P7dR8mSH", "dependency_type": "required"},   # Fabric API
                         {"project_id": "mOgUt4GM", "dependency_type": "optional"}],  # Mod Menu
        "game_versions": GAME_VERSIONS, "version_type": "beta" if beta else "release", "loaders": ["fabric"],
        "featured": True, "file_parts": ["file"], "primary_file": "file"}}, name, jar)
    made = json.loads(call("POST", f"{MODRINTH}/v2/version", {**auth, **kind}, data))
    if made["files"][0]["hashes"]["sha512"] != hashlib.sha512(jar).hexdigest():
        sys.exit("Error: the file on Modrinth is not the one sent")
    # Which sides it runs on: only v3 has this per version.
    call("PATCH", f"{MODRINTH}/v3/version/{made['id']}", {**auth, "Content-Type": "application/json"},
         json.dumps({"environment": "client_or_server_prefers_both"}).encode())
    print(f"uploaded to Modrinth as {made['id']}")


def curseforge(mode, version, notes, beta, name, jar):
    if not CURSEFORGE_PROJECT:
        sys.exit("Error: CURSEFORGE_PROJECT isn't filled in in publish.yml")
    auth = {"X-Api-Token": token("CURSEFORGE_TOKEN")}
    names = GAME_VERSIONS + ["Fabric", "Client", "Server"]
    unknown = set(names) - {g["name"] for g in json.loads(call("GET", f"{CURSEFORGE}/game/versions", auth))}
    if unknown:
        sys.exit(f"Error: CurseForge doesn't know {sorted(unknown)}")
    print("CurseForge knows every version, loader and side")
    if mode != "upload":
        return
    data, kind = form({"metadata": {
        "changelog": notes, "changelogType": "markdown", "displayName": f"{NAME} {version}", "gameVersionNames": names,
        "releaseType": "beta" if beta else "release",
        "relations": {"projects": [{"slug": "fabric-api", "type": "requiredDependency"},
                                   {"slug": "modmenu", "type": "optionalDependency"}]}}}, name, jar)
    made = json.loads(call("POST", f"{CURSEFORGE}/projects/{CURSEFORGE_PROJECT}/upload-file", {**auth, **kind}, data))
    print(f"uploaded to CurseForge as file {made['id']}")


def main():
    mode, tag, where = sys.argv[1:]
    github = {"Authorization": f"Bearer {token('GITHUB_TOKEN')}"}
    release = json.loads(call("GET", f"https://api.github.com/repos/{REPO}/releases/tags/{tag}", github))
    version = tag.removeprefix("v")
    name = f"{MOD_ID}-{version}.jar"
    asset = next((a for a in release["assets"] if a["name"] == name), None) or sys.exit(f"Error: {tag} has no {name} attached")
    jar = call("GET", asset["url"], {**github, "Accept": "application/octet-stream"})
    mod = json.loads(zipfile.ZipFile(io.BytesIO(jar)).read("fabric.mod.json"))
    if (mod["id"], mod["version"]) != (MOD_ID, version):
        sys.exit(f"Error: {name} says it is {mod['id']} {mod['version']}")
    print(f"{name} | {len(jar)} bytes | sha256 {hashlib.sha256(jar).hexdigest()} | {', '.join(GAME_VERSIONS)}")
    sites = {"modrinth": [modrinth], "curseforge": [curseforge], "both": [modrinth, curseforge]}[where]
    for site in sites:
        site(mode, version, release["body"] or "", release["prerelease"], name, jar)


if __name__ == "__main__":
    main()
