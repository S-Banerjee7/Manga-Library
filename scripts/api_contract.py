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
# Nested Java records with the same simple name must have distinct wire schemas.
schemas=doc["components"]["schemas"]
def ref(name):
    return {"$ref":"#/components/schemas/"+name}
def shape(name):
    if name.endswith("[]"):
        return {"type":"array","items":shape(name[:-2])}
    if name in ("string","boolean","number","integer"):
        return {"type":name}
    if name=="flag":
        return {"oneOf":[{"type":"boolean"},{"type":"integer","enum":[0,1]}]}
    return ref(name)
def model(name, fields, required=""):
    props={}
    for field in fields.split():
        key,_,kind=field.partition(":")
        props[key]=shape(kind or "string")
    schemas[name]={"type":"object","properties":props}
    if required:
        schemas[name]["required"]=required.split()
def operation(path,verb):
    return doc["paths"]["/api/"+path][verb]
def content(name):
    return {"application/json":{"schema":shape(name)}}
def body(path,name,verb="post"):
    operation(path,verb)["requestBody"]={"required":True,"content":content(name)}
def output(path,name,verb="get"):
    operation(path,verb)["responses"]["200"]["content"]=content(name)
model("SourcePick","key label edition language revision stamp confirm")
model("SourceOption","key name labels:string[]")
model("SourceDecision","label url ask via")
model("DestinationPanel","edition language stamp revision:integer options:SourceOption[] decisions:SourceDecision[]")
schemas["DestinationPanel"]["properties"]["selected"]={"type":"object","additionalProperties":shape("string")}
for route in ("admin/sources/{id}/destinations","library/{id}/destinations"):
    body(route,"SourcePick","put")
    output(route,"DestinationPanel","put")
output("admin/sources/{id}/destinations","DestinationPanel")
model("CreditReport","id day end maximum:integer original:number")
model("CreditEffect","day end original:number before:number after:number")
model("Error","message error status:integer path timestamp code reports:CreditReport[] fixed:CreditEffect[] total:number lifetime:number")
schemas["Error"]["properties"]["daily"]={"type":"object","additionalProperties":shape("number")}
model("Tour","step:integer edition:integer","step")
schemas["Tour"]["properties"]["step"].update(minimum=0,maximum=6)
schemas["Tour"]["properties"]["edition"].update(minimum=1,example=2)
model("Accent","accent","accent")
model("CatalogueSettings","combine:boolean kitsu:boolean")
model("ChartSelection","sources:string[] previous:string[]")
model("CollectionEdit","action name next ids:integer[]","action")
model("LabelEdit","kind revision:integer values:string[] reset:boolean","revision kind")
model("ReaderEdit","action username displayName password badges:string[]","action")
model("AlertEdit","action slot:integer name alerts:integer monthly:boolean entry:integer expectedRevision:integer","action")
schemas["AlertEdit"]["properties"]["action"]["enum"]="block allow pause resume rename unlink cancel revoke toggle preferences recap track untrack exclude include".split()
schemas["AlertEdit"]["properties"]["alerts"].update(minimum=0,maximum=1023,description="For toggle send one bit. Favorites 1, Bookmarks 2, Custom 4, Full library 8 alone, Reading 16, Rereading 32, Plan to Read 64, On Hold 128, Completed 256, Unclassified 512. Preferences accepts a whole mask and monthly.")
model("Delivery","general:boolean chapters expectedRevision:integer","general chapters")
schemas["Delivery"]["properties"]["chapters"]["enum"]=["library","favorites","off","tracked"]
model("TopicEdit","channel bit:integer enabled:boolean expectedRevision:integer","channel bit enabled")
schemas["TopicEdit"]["properties"]["bit"]["enum"]=[1,2,4,8,16,32,64,127,128]
schemas["TopicEdit"]["properties"]["bit"]["description"]="127 applies all optional channel settings with expectedRevision. 128 controls only Telegram chapters."
schemas["TopicEdit"]["properties"]["channel"]["enum"]=["mail","chat"]
model("DeleteReader","username","username")
model("Confirm","revision:integer","revision")
model("Listing","text","text")
model("Lookup","url","url")
model("ImportRow","raw title chapter review:boolean duplicate:boolean existing decision")
model("ImportBatch","rows:ImportRow[] policy creditToday:boolean","rows policy")
model("TelegramUser","id:integer is_bot:boolean")
model("TelegramChat","id:integer type")
model("TelegramMessage","message_id:integer text caption chat:TelegramChat from:TelegramUser document:TelegramDocument")
model("TelegramDocument","file_name")
model("TelegramCallback","id data from:TelegramUser message:TelegramMessage")
model("TelegramUpdate","update_id:integer message:TelegramMessage callback_query:TelegramCallback","update_id")
for path,name in {
    "account/appearance":"Accent","account/topics":"TopicEdit","collections":"CollectionEdit",
    "telegram/manage":"AlertEdit","admin/telegram/{id}/manage":"AlertEdit","telegram/webhook":"TelegramUpdate",
    "admin/catalogue-options":"CatalogueSettings","discover/chart-sources":"ChartSelection",
    "imports":"ImportBatch","library/{id}/confirm":"Confirm","sources/listing":"Listing","sources/lookup":"Lookup",
}.items():
    body(path,name)
body("admin/readers/{id}","DeleteReader","delete")
body("admin/readers/{id}","ReaderEdit","put")
body("library/{id}/labels","LabelEdit","put")
model("Session","csrf authenticated:boolean conversation","authenticated csrf")
model("AccessOptions","mode email:boolean full:boolean codeSeconds:integer resendSeconds:integer")
model("Zone","zone")
model("Topics","linked:flag mail_topics:integer chat_topics:integer chat_ready:boolean mail_ready:boolean revision:integer chat_general:flag mail_general:flag chat_chapters:flag mail_chapters:flag monthly:flag")
model("Reader","id:integer username role display_name avatar badges muted:flag banned:flag verified_email email_retry email_general:flag email_chapters reader_zone tier permissions:integer welcome_step:integer welcome_edition:integer joined_on joined_via deleted_on last_login last_read chats:integer titles:integer posts:integer")
model("Pair","url code")
model("Chat","slot:integer nickname connected last_used uses:integer paused:flag last_report delivery_error:flag ending")
model("Event","id:integer actor actor_id:integer action slot:integer subject series:integer created flag_id:integer")
model("AlertState","state bot linked:boolean links:Chat[] alerts:integer saved_alerts:integer alert_revision:integer shared_lists:flag tracking:Entry[] excluded:Entry[] events:Event[] monthly:flag blocked:flag")
model("Notice","through_id:integer id:integer created opened:flag message topic:integer target:integer reply_id:integer reply_series:integer departure_id:integer")
model("Notices","general:flag swipe:flag tab items:Notice[]")
model("ChapterAlert","through_id:integer id:integer entry_id:integer feed label created opened:flag title favorite:flag bookmark:flag tracked:flag chapter status url")
model("Comment","id:integer parent:integer reply_to:integer body name author_role badges created edited spoiler:flag removed:flag mine:flag")
model("Threads","admin:boolean page:integer rows:Comment[] threads:integer")
model("Activity","library:Entry[] progress:HistoryItem[] comments:Comment[]")
model("Comic","id:integer title format edition_uid authors artists tags genres aliases summary cover url total:integer publication published:integer community:number score:number reason")
model("Entry","id:integer title original_title custom_alert:flag canonical format chapter started:flag reading_start edition title_key manga:integer status favorite:flag bookmark:flag revision:integer notes shelves rating:number summary authors artists publication cover feed highest_position managed_link latest genres tags total:integer alerts_excluded:flag modified added")
model("EvidenceCheck","state recorded:integer missing:integer renamed:integer reordered:boolean spacingChanged:boolean sourcesChanged:boolean example")
model("HistoryItem","id:integer entry_id:integer title previous current_label chapter happened undone:flag origin source report_day report_zone event_uid session_uid reverses activity_basis active_gain:number original_gain:number count_before:number count_after:number credit_from:number credit_to:number credit_labels")
model("Release","label date title readerUrl")
model("SourceMapping","key method edition format language remote endpoint chapter rows label title synopsis identity permission pages:integer hours:integer priority:integer bearer:boolean")
model("SourceAction","action key revision:integer version:integer config:SourceMapping data reviewed:boolean","action key revision")
model("SourceRevision","id:integer source_key state revision:integer live_id:integer checked problem due config_json created tested title format affected:integer")
model("CoverageSample","revision:integer host tested labels:integer linked:integer missing:integer conflicts:integer repeated:integer additional:integer absent:integer active:boolean")
output("admin/sources/coverage","CoverageSample[]")
body("admin/sources","SourceAction")
output("admin/sources","SourceRevision[]")
model("EditionOption","id:integer title edition_uid format authors publication")
model("SourcePreview","items:Release[] synopsis editions:EditionOption[] key remote language capability adapter:boolean online:boolean duplicates:string[]")
output("admin/sources","SourcePreview","post")
model("Command","revision:integer action uid label target full:boolean confirm:boolean requestId reportId","revision action requestId")
model("ReadingPass","entry_id:integer uid edition_key start_label current_label original_target target full_pass:flag eligible:flag phase started closed open_slot:integer")
model("ActivityTotals","legacy:number ordinary:number reread:number total:number verified:number reported:number")
model("PassCount","phase amount:integer")
model("Lifetime","activity:ActivityTotals sessions:PassCount[] datedDays:integer longest:integer")
body("reading/{id}","Command")
output("reading/{id}","ReadingPass[]")
output("reading","Lifetime")
schemas["Backup"]["properties"]["sessions"]=shape("ReadingPass[]")
model("ChapterRow","id:integer label title date readerUrl read:flag sort_order:integer")
model("EnglishEvidence","items:Release[] series conflicts:string[]")
model("ReleasePage","items:ChapterRow[] more:boolean url enabled:boolean readLabels:string[] coverage series conflicts:string[] saved:EnglishEvidence destinations:DestinationPanel")
model("Update","id:integer title manga:integer label detected chapter")
model("Metadata","title genre tags publication summary manga:integer externalCover manual")
model("Recommendations","items:Comic[] more:boolean needsPreferences:boolean")
model("Count","name value:number count:integer id:integer")
model("Labels","genres:Count[] tags:Count[]")
model("Analytics","total:integer average:number completed:integer reading:integer review:integer ratings:Count[] statuses:Count[] collections:string[]")
model("Insights","started:integer matched:integer rated:integer favorites:integer updates:integer titles:integer activeDays:integer best:integer streak:integer zone gain:number step:number trend:Count[] gaps:Count[] genres:Count[] tags:Count[] formats:Count[] publications:Count[] leaders:Count[]")
model("Job","id:integer created state total:integer processed:integer applied:integer skipped:integer failed:integer preserved:integer failures:integer")
model("JobItem","id:integer job:integer raw_text title chapter state decision")
model("Dump","available:boolean state scanned:integer matched:integer")
model("Ops","people:Reader[] requests:integer errors:integer meanMs:number mailFailures:integer heap:number maxHeap:number jobs:integer batches:Job[] events:Event[]")
model("TableSize","label records:integer bytes:integer")
model("Health","online:boolean provider checked:integer schema_name mysql_version latency:number migration accounts:integer entries:integer bytes:integer records:integer quota:integer tables:TableSize[]")
model("Point","id filename actor origin status reason created:integer duration:integer original:integer size:integer expired:integer sha")
model("Points","points:Point[] warning")
model("Progress","monthly:boolean running:boolean configured:boolean stage keep:integer")
model("Target","series:integer entry:integer")
model("Staff","bits:integer rows:Report[]")
model("Report","id:integer body created status title")
model("TelegramReply","method text chat_id:integer message_id:integer reply_markup:Keyboard")
model("Keyboard","inline_keyboard:Button[][]")
model("Button","text url callback_data")
schemas["Counters"]={"type":"object","additionalProperties":{"type":"integer"}}
schemas["Page"]["properties"]["rows"]=shape("Entry[]")
schemas["Card"]["properties"].update(comic=ref("Comic"),entry=ref("Entry"))
schemas["Backup"]["properties"].update(entries=shape("Entry[]"),history=shape("HistoryItem[]"),chapters=shape("ChapterRow[]"),marks=shape("Comic[]"))
for path,name in {
    "session":"Session","access/options":"AccessOptions","account/appearance":"Accent","account/topics":"Topics",
    "me":"Reader","telegram":"AlertState","notices":"Notices","inbox":"ChapterAlert[]","comments/{series}":"Threads",
    "library/{id}":"Entry","library/{id}/chapters":"ChapterRow[]","library/{id}/releases":"ReleasePage",
    "history":"HistoryItem[]","history/{id}/evidence":"EvidenceCheck","labels":"Labels","analytics":"Analytics","insights":"Insights","collections":"Counters",
    "editions/{uid}":"Comic","recommendations":"Comic[]","explore":"Comic[]","updates":"Update[]","staff":"Staff",
    "admin/bans":"Comic[]","admin/catalogue-options":"CatalogueSettings","admin/database/health":"Health",
    "admin/database/history":"Points","admin/database/progress":"Progress","admin/departures":"Reader[]",
    "admin/gmail":"Reader[]","admin/log":"Event[]","admin/operations":"Ops","admin/providers":"Counters",
    "admin/readers":"Reader[]","admin/readers/{id}":"Activity","admin/telegram/{id}":"AlertState","admin/title":"Target",
    "catalogue/dump":"Dump","imports":"Job[]","imports/{id}":"JobItem[]",
}.items():
    output(path,name)
for path,name in {
    "telegram/link":"Pair","telegram/webhook":"TelegramReply","account/appearance":"Accent","account/time-zone":"Zone",
    "admin/catalogue-options":"CatalogueSettings","admin/database/backup":"Progress","imports/preview":"ImportRow[]",
    "library/{id}/readers":"ReleasePage","library/{id}/releases":"ReleasePage","recommendations/more":"Recommendations",
    "sources/listing":"Metadata","sources/lookup":"Metadata",
}.items():
    output(path,name,"post")
output("library/{id}/quick","Entry","put")
for field in operation("notices","post")["parameters"]:
    if field["name"]=="action":
        field["schema"]["enum"]="general updates swipe delivery dismiss release seen read open clear-general clear-updates clear-favorites".split()
    if field["name"]=="item":
        field["description"]="Use through_id from the corresponding server list for a clear action. Other actions take a notice ID or preference flag."
params=operation("comments/{series}","get")["parameters"]
if not any(p["name"]=="focus" for p in params):
    params.append({"name":"focus","in":"query","required":False,"schema":{"type":"integer","format":"int64"}})
# Springdoc merges nested records named State and Selection across controllers.
model("MoriartyPolicy","global:boolean enabled:boolean personal:boolean external:boolean guide:boolean taste:boolean review:boolean minutes:integer exchanges:integer")
model("ProviderKeys","groq:boolean cloudflare:boolean openrouter:boolean")
model("ModelMetric","days_ago:integer provider model task channel outcome attempts:integer latency:number inputs:integer outputs:integer recent")
model("ChapterCoverage","editions:integer destinations:integer conflicts:integer catalogue:integer")
model("CapabilityTest","provider model capability result checked")
model("LilyCapability","capability enabled:flag passed:flag available:boolean models:string[] formats revision:integer tested outcome")
model("FileActivity","capability outcome created")
model("LilyFeatureStatus","features:LilyCapability[] events:FileActivity[]")
output("admin/lily/features","LilyFeatureStatus")
model("ModelRegistry","options:Options routes:Route[] checks:CapabilityTest[] keys:ProviderKeys metrics:ModelMetric[] coverage:ChapterCoverage","options routes keys metrics coverage")
model("ProviderDiscovery","models:string[]","models")
model("ProviderTest","result","result")
output("admin/moriarty/registry","ModelRegistry")
output("admin/moriarty/registry/discover","ProviderDiscovery","post")
output("admin/moriarty/registry/test","ProviderTest","post")
art=doc["paths"]["/api/background/{surface}/{variant}"]["get"]
art["description"]="Anonymous only for login/desktop and login/mobile. Dashboard artwork requires a session. A null content field selects bundled artwork."
art["security"]=[{},{"session":[]}]
art["x-access"]="public login art or authenticated dashboard"
model("MoriartyEntry","id:integer revision:integer","id revision")
model("ShelfApproval","shelf entries:MoriartyEntry[]","shelf entries")
model("MoriartyChoice","id:integer title revision:integer shelves chapter latest")
model("MoriartyReply","answer assisted:boolean notes:string[] route hits:Comic[] entries:MoriartyChoice[]","answer")
model("MoriartyAction","id:integer batch entry_id:integer title shelf target:integer linked approved undone eligible:flag")
model("MoriartyModel","name model endpoint ready:boolean retryAt")
model("ModelCheck","latencyMs:integer outcome")
model("LastChecks","groq:ModelCheck openrouter:ModelCheck")
model("MoriartyHealth","models:MoriartyModel[] reasoning:MoriartyModel[] active:integer last:LastChecks")
model("CaseProposal","token actor:integer edition stamp field before after reason")
model("MoriartyIssue","id:integer title edition_uid issue format total:integer publication stamp dismiss spacing:CaseProposal")
model("CaseSource","source_key state problem latest checked priority:integer")
model("CaseOrigin","provider remote_key")
model("CaseEdition","id:integer title format authors publication total:integer reason")
model("CaseInspection","choices:CaseProposal[] sources:CaseSource[] origins:CaseOrigin[] related:CaseEdition[] conflicts:string[]")
model("CaseRecord","id:integer batch actor:integer edition title field_name evidence previous_value approved_value was_pinned:flag approved undone")
model("FitMatch","id:integer title taste:Taste")
model("PageFit","themes:string[] count:integer matches:FitMatch[]")
output("moriarty/highlights","PageFit","post")
output("admin/moriarty/cases","MoriartyIssue[]")
output("admin/moriarty/cases/{edition}/inspect","CaseInspection","post")
output("admin/moriarty/cases/history","CaseRecord[]")
model("MoriartyReader","id:integer label cap:integer credited:integer")
model("MoriartyUsage","actor:integer provider task attempts:integer")
model("MoriartyAdmin","controls:Controls health:MoriartyHealth readers:MoriartyReader[] usage:MoriartyUsage[]")
output("moriarty","MoriartyPolicy")
output("moriarty/ask","MoriartyReply","post")
output("moriarty/history","MoriartyAction[]")
output("admin/moriarty","MoriartyAdmin")
schemas["ReviewInput"]["properties"]["rows"]["items"]["items"]["enum"]=[
    "EXACT","SIMILAR","AMBIGUOUS","UNRESOLVED","CONFLICT","FRACTIONAL","SPECIAL","STANDARD"]
for path,verbs in doc["paths"].items():
    for method,op in verbs.items():
        responses=op["responses"]
        if path not in ["/api/login","/api/logout","/api/session","/api/telegram/webhook"]:
            for code,reason in [("400","Invalid request"),("404","Resource unavailable"),("409","Duplicate or stale revision")]:
                responses[code]={"description":reason,"content":content("Error")}
        for code in ("401","403","429"):
            if code in responses:
                responses[code]["description"]=responses[code]["description"].split(". May")[0]+". May return an empty body."
        if path.endswith(("/art","/source-cover","/covers/{id}","/export/{format}","/download/{id}")) and method=="get":
            responses["200"]["content"]={"application/octet-stream":{"schema":{"type":"string","format":"binary"}}}
        if "requestBody" in op and not op["requestBody"].get("content"):
            raise SystemExit(f"Missing body {path}")

dest = root / "docs/openapi.json"
if args.check:
    if json.loads(dest.read_text()) != doc:
        expected=json.loads(dest.read_text())
        for group,a,b in [("path",expected["paths"],doc["paths"]),("model",expected["components"]["schemas"],schemas)]:
            for key in sorted(a.keys()|b.keys()):
                if a.get(key)!=b.get(key):
                    print("Changed",group,key)
        raise SystemExit("API contract drift. Regenerate with python3 scripts/api_contract.py and review.")
else:
    dest.write_text(json.dumps(doc, sort_keys=True, indent=2, ensure_ascii=False)+"\n")
print(len(doc["paths"]), "API paths")
