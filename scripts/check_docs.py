"""Check repository links, public page assets and configuration without credentials."""
import json
from pathlib import Path
import re
import subprocess
from urllib.parse import unquote, urlsplit

root = Path(__file__).resolve().parents[1]
errors = []
docs = {root / f for f in subprocess.check_output(
    ["git","ls-files","--","*.md"], cwd=root, text=True).splitlines()}
docs.update((root/"docs").glob("*.md"))
for name in ("OPERATIONS", "RELEASE", "ONBOARDING", "CONFIGURATION"):
    docs.add(root/"docs"/(name+".md"))

def anchors(page):
    titles = re.findall(r"^#+ +(.+)$", page, re.M)
    return {re.sub(r"[^\w -]","", title.lower()).replace(" ","-") for title in titles}

for doc in sorted(docs):
    if not doc.is_file():
        errors.append(f"Missing {doc.name}")
        continue
    source = re.sub(r"```.*?```","",doc.read_text(),flags=re.S)
    for link in re.findall(r"\]\(([^) ]+)\)",source):
        url=urlsplit(link)
        if url.scheme or url.netloc:
            continue
        target=doc.parent/unquote(url.path) if url.path else doc
        if not target.exists() or (url.fragment and target.suffix==".md" and
                unquote(url.fragment) not in anchors(target.read_text())):
            errors.append(f"{doc.name} broken link {link}")

public=root/"frontend/public"
for name in ["about.html","privacy.html","terms.html"]:
    html=(public/name).read_text()
    for href in re.findall(r'(?:href|src)="([^"]+)"',html):
        url=urlsplit(href)
        if url.scheme or url.netloc or href == "/":
            continue
        page=public/(url.path.lstrip("/") or name)
        if not page.is_file() or (url.fragment and f'id="{url.fragment}"' not in page.read_text()):
            errors.append(f"{name} missing {href}")
    if 'href="/privacy.html"' not in html or "Glypharyn" not in html:
        errors.append(f"{name} missing identity or privacy link")

config=(root/"docs/CONFIGURATION.md").read_text()
example=(root/".env.example").read_text()
keys=set(re.findall(r"^(?:# )?([A-Z][A-Z0-9_]+)=",example,re.M))
main=root/"backend/src/main"
used=set()
for source in [root/"docker-compose.yml",main/"resources/application.yml",*(main/"java").rglob("*.java")]:
    used.update(re.findall(r'(?:\$\{|System\.getenv\(")([A-Z][A-Z0-9_]+)',source.read_text()))
for key in sorted(keys|used):
    if key not in keys or not re.search(r"\b"+key+r"\b",config):
        errors.append(f"Check .env.example and docs/CONFIGURATION.md for {key}")
paths=json.loads((root/"docs/openapi.json").read_text())["paths"]
for route in ("/api/me/welcome","/api/admin/capacity","/api/login","/api/logout"):
    if route not in paths:
        errors.append(f"Missing API route {route}")
latest=max(int(p.name.split("__")[0][1:]) for p in (main/"resources/db/migration").glob("V*__*.sql"))
if f"Flyway V{latest}" not in (root/"frontend/e2e/z-readers.spec.ts").read_text():
    errors.append("Update the disposable schema check for the new migration")
if errors:
    raise SystemExit("\n".join(errors))
print(f"Verified {len(docs)} guides, {len(keys)} configuration keys, {len(paths)} API paths and schema {latest}")
