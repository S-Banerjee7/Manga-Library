"""Against a disposable local instance with metadata disabled. Requires requests."""
import os,time,uuid,requests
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
assert api("admin/database/health")["migration"]=="26"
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
