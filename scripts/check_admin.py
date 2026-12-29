"""Against a disposable local instance with metadata disabled. Requires requests."""
import os,time,uuid,requests,statistics
from concurrent.futures import ThreadPoolExecutor
if os.getenv("TEST_DISPOSABLE")!="yes":
    raise SystemExit("Requires a disposable server. See TESTING.md")
url="http://127.0.0.1:"+str(int(os.getenv("API_PORT","8080")))+"/api/"
s=requests.Session()
def api(path,data=None,method=None,status=200):
    r=s.request(method or ("POST" if data is not None else "GET"),url+path,json=data,timeout=30)
    assert r.status_code==status,(path,r.status_code,r.text[:140])
    return r.json() if r.content and r.ok else None
assert s.get(url+"library").status_code==401
for path,needle in [("about.html",'<a href="/privacy.html">Privacy Policy</a>'),
                    ("privacy.html","gmail.send"),("terms.html","Glypharyn"),
                    ("info.css","body"),("glyph.svg","<svg"),("google0ba1f8e18047e69f.html","google-site-verification")]:
    response=requests.get(url[:-4]+path,timeout=10,allow_redirects=False)
    assert response.status_code==200 and needle in response.text,path
robots=requests.get(url[:-4]+"robots.txt",timeout=10,allow_redirects=False)
assert robots.status_code==200 and robots.headers["Content-Type"].startswith("text/plain")
assert "Allow: /privacy.html" in robots.text and "Disallow: /api/" in robots.text
assert s.post(url+"login").status_code==403
s.headers['X-CSRF-TOKEN']=api("session")["csrf"]
assert s.post(url+"login",data=dict(username="admin",password=os.environ["ADMIN_PASSWORD"])).status_code==204
s.headers['X-CSRF-TOKEN']=api("session")["csrf"]
# Requires an empty disposable database with metadata disabled.
assert api("library")["total"]==0 and len(api("admin/readers"))==1
assert api("admin/capacity")==dict(used=1,remaining=4,limit=5)
assert api("admin/database/health")["migration"]=="28"
assert api("admin/gmail/health")["configured"] is False
robots=requests.get(url[:-4]+"robots.txt",timeout=10)
assert robots.status_code==200
assert "Disallow: /api/" in robots.text
admin=s
series=918001
mark=dict(manga=series,source_title="Lily Field",source_format="manhwa",source_genres="Adventure",source_tags="Magic",source_summary="Journey",bookmark=True,favorite=False)
api("restore",dict(version=4,entries=[],history=[],chapters=[],marks=[mark]))
uid=api("library",dict(title="Lily Field",chapter="40.1",manga=series))
record=api(f"library/{uid}")
config=dict(key="preview",remote="book",edition=record["edition_uid"],format="manhwa",language="en",
            method="link",endpoint="https://example.org/series/{id}",chapter="",rows="",label="",identity="",
            title="",synopsis="",permission="",pages=1,hours=12,priority=50,bearer=False)
assert len(api("admin/sources",dict(action="preview",key="preview",config=config,data="",revision=0,version=0,reviewed=False))["items"])==2
for rev,action in enumerate(("draft","test","activate","disable")):
    version=api("admin/sources")[0]["id"] if rev else 0
    api("admin/sources",dict(action=action,key="preview",config=config,data="",revision=rev,version=version,reviewed=True))
    source=api("admin/sources")[0]
    assert source["revision"]==rev+1
    if action=="activate":
        assert api(f"library/{uid}")["managed_link"]=="https://example.org/series/book"
assert not api(f"library/{uid}").get("managed_link")
session=str(uuid.uuid4())
for action,label in (("start","0"),("read","10"),("pause",""),("resume",""),("read","20"),("full","")):
    api(f"reading/{uid}",dict(action=action,revision=api(f"library/{uid}")["revision"],uid=session,
        label=label,target="20",full=True,confirm=True,requestId=session if action=="start" else str(uuid.uuid4())))
assert api(f"reading/{uid}")[0]["phase"]=="full"
assert api(f"library/{uid}")["chapter"]=="40.1"
assert api("reading")["activity"]["reread"]==20
backup=api("export/json")
assert backup["version"]==5 and backup["sessions"][0]["phase"]=="full"
job=api("admin/restoration?mode=replace&confirm=REPLACE",backup)
for _ in range(100):
    result=api("admin/restoration")
    assert result["id"]==job["id"]
    if result["stage"]!="running":break
    time.sleep(.1)
assert result["stage"]=="done",result["message"]
second=api("export/json")
uid=second["entries"][0]["id"]
assert second["sessions"][0]["uid"]==session and api("reading")["activity"]["reread"]==20
assert [x["report_day"] for x in second["history"]]==[x["report_day"] for x in backup["history"]]
# A bad replacement cannot delete the already restored library.
bad=dict(second,history=[dict(second["history"][0],session_uid=str(uuid.uuid4()))])
api("admin/restoration?mode=replace&confirm=REPLACE",bad)
for _ in range(100):
    result=api("admin/restoration")
    if result["stage"]!="running":break
    time.sleep(.1)
assert result["stage"]=="failed"
assert api(f"reading/{uid}")[0]["uid"]==session
api("admin/restoration?mode=merge",second)
for _ in range(100):
    result=api("admin/restoration")
    if result["stage"]!="running":break
    time.sleep(.1)
assert result["stage"]=="done" and result["added"]==0
assert api("reading")["activity"]["reread"]==20

def position():
    return api(f"library/{uid}")["revision"]
def command(action,label="",status=200):
    api(f"reading/{uid}",dict(action=action,revision=position(),uid=another,label=label,target="40",
        full=True,confirm=True,requestId=another if action=="start" else str(uuid.uuid4())),status=status)
another=str(uuid.uuid4())
command("start","0")
# Test a replacement source while a reread is open. No remote request.
v1=api("admin/sources")[0]["id"]
def change(action,version,settings=config,status=200):
    rev=api("admin/sources")[0]["revision"]
    api("admin/sources",dict(action=action,key="preview",config=settings,data="",revision=rev,
        version=version,reviewed=True),status=status)
change("test",v1)
change("activate",v1)
change("draft",0,dict(config,endpoint="https://example.org/second/{id}"))
v2=api("admin/sources")[0]["id"]
assert v2!=v1
change("activate",v2,status=400)
assert api(f"library/{uid}")["managed_link"]=="https://example.org/series/book"
for v,route in [(v2,"second"),(v1,"series")]:
    change("test",v)
    change("activate",v)
    assert api(f"library/{uid}")["managed_link"]==f"https://example.org/{route}/book"
    assert api(f"reading/{uid}")[0]["uid"]==another
change("disable",v1)
# Identical requests race on one revision. Exactly one can commit.
payload=dict(action="read",revision=position(),uid=another,label="10",target="40",
    full=True,confirm=True,requestId=str(uuid.uuid4()))
def duplicate(_):
    return requests.post(url+f"reading/{uid}",cookies=s.cookies.copy(),headers=dict(s.headers),
        json=payload,timeout=30).status_code
with ThreadPoolExecutor(2) as pool:
    assert sorted(pool.map(duplicate,range(2)))==[200,409]
assert api("reading")["activity"]["reread"]==30
api(f"library/{uid}/quick",dict(revision=position(),status="Dropped",confirmed=True),"PUT")
command("read","11",400)
api(f"library/{uid}/quick",dict(revision=position(),status="Reading",confirmed=True),"PUT")
assert api(f"reading/{uid}")[0]["phase"]=="paused"
command("resume")
command("correct","40")
command("full",status=400)
command("partial")
totals=api("reading")
assert totals["activity"]==dict(ordinary=0,legacy=0,reread=30,total=30)
assert {row["phase"]:row["amount"] for row in totals["sessions"]}==dict(full=1,partial=1)
assert api(f"library/{uid}")["chapter"]=="40.1"
print("Personal restore rollback, merge, source rollback, concurrent requests, paused and corrected sessions passed")
root=api(f"comments/{series}",dict(body="Welcome",spoiler=False))
assert api(f"comments/{series}")["rows"][0]["author_role"]=="ADMIN"
pwd="A1!"+uuid.uuid4().hex
api("admin/readers",dict(username="testreader",password=pwd))
reader=next(r for r in api("admin/readers") if r["role"]=="READER")
base="admin/readers/"+str(reader["id"])
def sign(name,password,expected=204):
    global s
    s=requests.Session()
    s.headers["X-CSRF-TOKEN"]=api("session")["csrf"]
    assert s.post(url+"login",data=dict(username=name,password=password)).status_code==expected
    if expected==204:s.headers["X-CSRF-TOKEN"]=api("session")["csrf"]
def act(action,**props):
    return api(base,dict(action=action,**props),"PUT")
sign("testreader",pwd)
readerSession=s
for path in ["admin/capacity","admin/bans","admin/log","admin/readers","admin/gmail/health",base]:
    api(path,status=403)
api("admin/gmail/test",{},status=403)
banpath=f"admin/bans/{series}"
api(banpath,{},"PUT",403)
api(banpath,method="DELETE",status=403)
api(base,dict(action="unban"),"PUT",403)
api("me",dict(displayName="Explorer",badges=["Staff"],role="ADMIN"),"PUT")
assert api("me")["role"]=="READER" and not api("me")["badges"]
api("admin/sources",status=403)
assert not api(f"reading/{uid}")
entry=api("library",dict(title="Lily field",manga=series,chapter="3"))
revision=api("library/"+str(entry))["revision"]
api("progress",[dict(id=entry,revision=revision,action="add",amount=1)])
reply=api(f"comments/{series}",dict(body="Thanks",spoiler=False,parent=root))
feed="discover/feed?format=manhwa&q=Lily"
assert len(api(feed)["cards"])==1
s=admin
assert api(base)["progress"][0]["chapter"]=="4"
api("admin/readers/1",dict(action="ban"),"PUT",404)
api(base,dict(action="profile",username="testreader",badges=["Admin"]),"PUT",400)
act("profile",username="testreader",displayName="Rose",badges=["Early reader","Archivist"])
post=api(f"comments/{series}")["rows"][1]
assert "Archivist" in post["badges"] and post["author_role"]=="READER" and post["name"]=="Rose"
act("mute")
api(banpath,{},"PUT")
assert api("admin/bans")[0]["id"]==series
s=readerSession
assert not api(feed)["cards"] and api("library")["total"]==1
api(f"comments/{series}",dict(body="Test",spoiler=False),status=403)
api(f"comments/{series}/{reply}",dict(body="Test",spoiler=False),"PUT",403)
s=admin
act("unmute")
api(banpath,method="DELETE")
api(base+"/comments/"+str(reply),method="DELETE")
s=readerSession
assert api(feed)["cards"][0]["entry"]["chapter"]=="4"
s=admin
act("ban")
s=readerSession
api("library",status=401)
sign("testreader",pwd,401)
s=admin
act("unban")
sign("testreader",pwd)
readerSession=s
s=admin
api(base,dict(action="profile",username="newreader",displayName="Rose",badges=["Collector"]),"PUT",400)
act("profile",username="testreader",displayName="Rose",badges=["Collector"])
s=readerSession
assert api("library")["total"]==1
readerSession=s
s=admin
newpwd="A1!"+uuid.uuid4().hex
act("reset password",password=newpwd)
assert newpwd not in str(api("admin/log"))
s=readerSession
api("library",status=401)
sign("testreader",newpwd)
assert api("me")["badges"]=="Collector"
print("Admin isolation, progress, badges, mute, removal, title bans, session expiry, permanent username and reset passed")

# Each identity gets its own session and library. Use only the disposable API.
readers=[(admin,uid),(s,entry)]
for i in range(3):
    s=admin
    name="sample"+str(i)
    password="A1!"+uuid.uuid4().hex
    api("admin/readers",dict(username=name,password=password))
    sign(name,password)
    key=api("library",dict(title="Reader "+str(i),chapter=str(i)))
    readers.append((s,key))
def mixed(item):
    client,key=item
    times=[]
    for path in [f"library/{key}","reading","library",f"reading/{key}","export/json"]*3:
        start=time.perf_counter()
        response=client.get(url+path,timeout=30)
        assert response.status_code==200,(path,response.status_code)
        if path=="export/json":
            assert [e["id"] for e in response.json()["entries"]]==[key]
        times.append((time.perf_counter()-start)*1000)
    return times
with ThreadPoolExecutor(5) as pool:
    times=sorted(t for group in pool.map(mixed,readers) for t in group)
print("Five authenticated readers, %d mixed requests, median %.1f ms, p95 %.1f ms" %
      (len(times),statistics.median(times),times[71]))
