"""Export the disposable Springdoc contract plus endpoints owned by Security."""
import argparse
import json
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("--check", action="store_true")
parser.add_argument("--source", type=Path, default=root / "backend/target/openapi.json")
args = parser.parse_args()
doc = json.loads(args.source.read_text())
doc["info"] = {"title": "Glypharyn API", "version": "unversioned",
               "description": "Same-origin sessions. Fetch /api/session before sign-in and again after authentication. See API_DOCUMENTATION.md for dynamic response examples and additional permission checks."}
doc["servers"] = [{"url": "/"}]
doc["components"]["securitySchemes"] = {
    "session": {"type":"apiKey","in":"cookie","name":"JSESSIONID"},
    "csrf": {"type":"apiKey","in":"header","name":"X-CSRF-TOKEN"},
    "webhook": {"type":"apiKey","in":"header","name":"X-Telegram-Bot-Api-Secret-Token"}}
for action in ["login","logout"]:
    doc["paths"]["/api/"+action] = {"post": {"operationId":action, "responses":{"204":{"description":"Session changed"}}}}
doc["paths"]["/api/login"]["post"]["requestBody"] = {
    "required":True, "content":{"application/x-www-form-urlencoded":{"schema":{
        "type":"object", "required":["username","password"],"properties":{
            "username":{"type":"string"},"password":{"type":"string","format":"password"},
            "remember":{"type":"string","example":"yes"}}}}}}
for path, verbs in doc["paths"].items():
    for verb, op in verbs.items():
        public = path in ("/api/access/options","/api/access/request","/api/access/complete","/api/session","/api/login")
        security = {} if public else {"session":[]}
        role = "public" if public else "authenticated"
        if verb not in ("get","head"):
            security["csrf"] = []
        if path.startswith("/api/admin/") or path in ("/api/catalogue/dump","/api/restore","/api/enrich"):
            role = "administrator"
        if path.startswith("/api/staff") or path == "/api/discover/chart-sources":
            role = "authorized staff"
        if path == "/api/telegram/webhook":
            security, role = {"webhook":[]}, "telegram"
        op["security"] = [security] if security else []
        op["x-access"] = role
        if "session" in security:
            op["responses"].setdefault("401", {"description":"Sign in again"})
        if security:
            op["responses"].setdefault("403", {"description":"Check access, CSRF or webhook credentials"})
        if path == "/api/login":
            op["responses"].update({"401":{"description":"Sign-in failed"},"429":{"description":"Wait before retrying"}})
for name,fields in {"Capacity":["limit","remaining","used"],"Tour":["step"]}.items():
    doc["components"]["schemas"][name]={"type":"object","required":fields,"properties":{
        k:{"type":"integer","minimum":1 if k=="limit" else 0,**({"maximum":6} if k=="step" else {})}
        for k in fields}}
dest = root / "docs/openapi.json"
if args.check:
    if json.loads(dest.read_text()) != doc:
        raise SystemExit("API contract drift. Regenerate with python3 scripts/api_contract.py and review.")
else:
    dest.write_text(json.dumps(doc, sort_keys=True, indent=2, ensure_ascii=False)+"\n")
print(len(doc["paths"]), "API paths")
