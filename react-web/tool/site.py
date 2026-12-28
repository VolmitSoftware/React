"""Puts the compiled client and the files under web/web together: jaspr/ for
hosting, local/ to open from disk, checks/ for the browser checks. tool/web.sh
runs it."""
import base64
import json
import os
from pathlib import Path
import shutil
from urllib.parse import unquote, urlparse

root = Path(__file__).resolve().parents[1]
source = root / "web/web"
build = Path(os.environ["BUILD_DIR"])
work = build / "work"
# The faces that the theme uses. Everything else in the package stays out.
fonts = ("Inter-400-700.woff2", "lucide.woff2", "Hack-Regular.woff2", "Hack-Bold.woff2", "LICENSE.txt", "NOTICES.txt")
# Files that a tag loads. A program never reads them, so they need no script.
tags = {".css", ".html", ".ico", ".js", ".ttf", ".webmanifest", ".woff", ".woff2"}


def package(name):
    config = json.loads((root / "web/.dart_tool/package_config.json").read_text())
    entry = next(entry for entry in config["packages"] if entry["name"] == name)
    folder = entry["rootUri"]
    base = root / "web/.dart_tool"
    path = Path(unquote(urlparse(folder).path)) if folder.startswith("file:") else base / folder
    return (path / entry.get("packageUri", "lib/")).resolve()


output = {}
for file in sorted(source.rglob("*")):
    name = file.relative_to(source).as_posix()
    if file.is_file() and file.suffix not in {".dart", ".md"} and not file.name.startswith("."):
        output[name] = file.read_bytes()
for file in work.glob("main.client.dart.js*"):
    if file.suffix != ".deps":
        output[file.name] = file.read_bytes()
locales = sorted(folder.name for folder in (root / "languages").iterdir() if folder.is_dir())
for locale in locales:
    # The texts lie in one file per area and are published as one per language.
    areas = [json.loads((root / f"languages/{locale}/{area.name}").read_text())
             for area in sorted((root / "languages/en_US").glob("*.json"))]
    texts = {key: text for area in areas for key, text in area.items()}
    output[f"languages/{locale}.json"] = (json.dumps(texts, ensure_ascii=False, indent=2) + "\n").encode()
    if f"manifests/{locale}.webmanifest" not in output:
        raise SystemExit(f"{locale} has no install manifest")
output["react-mcp.mjs"] = (work / "react-mcp.mjs").read_bytes()
folder = package("arcane_ui_jaspr") / "fonts"
for name in fonts:
    output[f"packages/arcane_ui_jaspr/fonts/{name}"] = (folder / name).read_bytes()
# The servers that a page on disk shows. It cannot reach a real one, and the
# hosted page never shows them.
samples = {f"sample/{file.name}": file.read_bytes() for file in sorted((work / "sample").glob("*.json"))}
if "sample/index.json" not in samples:
    raise SystemExit("There is no sample data")
page = output["index.html"].decode()
if page.count("<!-- base -->\n") != 1:
    raise SystemExit("index.html needs one <!-- base --> line")


def write(place, entries):
    target = build / place
    # An open page reads the old build until the new one is complete.
    fresh = target.with_name(place + ".new")
    shutil.rmtree(fresh, ignore_errors=True)
    for name, data in entries.items():
        path = fresh / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    shutil.rmtree(target, ignore_errors=True)
    fresh.rename(target)
    print(f"{len(entries)} files in {target}, {sum(map(len, entries.values())) / 1e6:.1f} MB")


# Routes are paths, so the page needs to know where its files are.
write("jaspr", {**output, "index.html": page.replace("<!-- base -->", '<base href="/">').encode()})
write("local", {
    **output,
    "index.html": page.replace("<!-- base -->\n", "").replace(" crossorigin", "").encode(),
    **{f"files/{name}.js": b'document.currentScript.receive("' + base64.b64encode(data) + b'");'
       for name, data in {**output, **samples}.items() if Path(name).suffix not in tags},
})
write("checks", {**samples, "sample_api.js": (work / "sample_api.js").read_bytes()})
