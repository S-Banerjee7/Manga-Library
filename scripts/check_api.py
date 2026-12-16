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
assert s.post(url+"login").status_code==403
s.headers['X-CSRF-TOKEN']=api("session")["csrf"]
assert s.post(url+"login",data=dict(username="admin",password=os.environ["ADMIN_PASSWORD"])).status_code==204
s.headers['X-CSRF-TOKEN']=api("session")["csrf"]
assert api("profile")=={"username":"admin","role":"ADMIN"}
# Build a tiny offline catalogue from a synthetic v2 backup on an empty database.
assert api("library")["total"] == 0, "Use a fresh disposable installation."
def fixture(n, genres, tags):
    return dict(id=n, title="Fixture "+str(n), chapter="120.10", status="Reading",
                manga=n, source_genres=genres, source_tags=tags,
                added="2026-01-01T00:00:00", modified="2026-01-01T00:00:00")
assert api("restore", dict(version=2, entries=[fixture(11,"History","Royalty"),
    fixture(12,"Fantasy","Time Travel")], chapters=[], history=[])) == 2
def record(n):
    return next(e for e in api("library")["rows"] if e["manga"] == n)
def remove(n):
    row = record(n)
    api(f"library/{row['id']}?revision={row['revision']}", method="DELETE")
# Readers share a discussion per catalogue edition, never a reading position.
admin=s
comment=api("comments/11",dict(body="First post",spoiler=True))
api("comments/11",dict(spoiler=False,body=" "),status=400)
password=uuid.uuid4().hex
api("admin/readers",dict(username="discussion-reader",password=password))
s=requests.Session()
s.headers["X-CSRF-TOKEN"]=api("session")["csrf"]
assert s.post(url+"login",data=dict(username="discussion-reader",password=password)).status_code==204
s.headers["X-CSRF-TOKEN"]=api("session")["csrf"]
assert not api("library")["total"] and not api("insights")["updates"]
post=api("comments/11")["rows"][0]
assert post["spoiler"] and not post["mine"] and "username" not in post and "chapter" not in post
api(f"comments/11/{comment}",dict(spoiler=False,body="Not allowed"),"PUT",404)
api(f"comments/11/{comment}",method="DELETE",status=404)
api("comments/12",dict(spoiler=False,body="Cross edition",parent=comment),status=404)
reply=api("comments/11",dict(spoiler=False,body="Reply",parent=comment))
api(f"comments/11/{reply}",dict(spoiler=False,body="Edited"),"PUT")
assert not api("comments/12")["threads"]
s=admin
api(f"comments/11/{comment}",method="DELETE")
thread=api("comments/11")["rows"]
assert thread[0]["removed"] and not thread[0]["body"] and thread[1]["body"]=="Edited"
api(f"comments/11/{reply}",method="DELETE")
assert api("comments/11")["rows"][1]["removed"]
print("Reader discussion, edition separation, permissions and moderation passed")
remove(12)
def change(kind, values, reset=False):
    row = record(11)
    path = f"library/{row['id']}/labels"
    data = dict(revision=row["revision"], kind=kind, values=values, reset=reset)
    api(path, data, "PUT")
    api(path, data, "PUT", 409)
def score():
    return next(r for r in api("recommendations") if r["id"] == 12)["score"]
assert score() == 0
change("genres", ["fantasy","Fantasy"])
genre_score = score()
assert genre_score > 0
change("tags", ["Time Travel"])
combined = score()
assert combined > genre_score
assert api("library?genres=fantasy&tags=Time%20Travel")["total"] == 1
assert api("library?genres=History")["total"] == 0
backup = api("export/json")
remove(11)
assert api("restore", backup) == 1 and score() == combined
change("genres", [], True)
assert record(11)["genres"] == "History" and 0 < score() < combined
change("tags", [])
assert score() == 0 and record(11)["tags"] == ""
change("tags", [], True)
assert record(11)["tags"] == "Royalty"
remove(11)
print("Offline genre and tag ranking, revisions, filters, backup and reset passed", genre_score, combined)
name="Sample-"+uuid.uuid4().hex[:8]
def preview(text,fmt="txt"):
    return api("imports/preview",dict(text=text,format=fmt))
assert preview('"Test, Name",120.10',"csv")[0]["title"]=="Test, Name"
assert preview('[{"title":"86","chapter":"120.10"}]',"json")[0]["chapter"]=="120.10"
def enqueue(rows,policy="keep"):
    return api("imports",dict(rows=rows,policy=policy))
def wait(job,state="done"):
    for _ in range(150):
        result=next(x for x in api("imports") if x["id"]==job)
        if result["state"]==state:return result
        time.sleep(.1)
    raise TimeoutError(result)
def control(job,action):api(f"imports/{job}/{action}",{})
def find():return api("library?q="+name)["rows"]
first=enqueue(preview(f"{name} 121"))
assert wait(first)["applied"]==1
entry=find()[0]
assert wait(enqueue(preview(f"{name.lower()} 122")))["skipped"]==1
assert len(find())==1 and find()[0]["chapter"]=="121"
job=enqueue(preview("\n".join(f"{name} {i}" for i in [122,123,124])),"higher")
assert wait(job)["applied"]==3
control(job,"rollback")
assert wait(job,"reversed")["preserved"]==0 and find()[0]["chapter"]=="121"
row=find()[0]
ref=dict(id=row["id"],revision=row["revision"])
api("ratings",dict(titles=[ref],rating=4.25),"PUT",400)
api("ratings",dict(titles=[ref],rating=4.5),"PUT")
api("progress",[dict(**ref,action="add",amount=1)],status=409)
assert find()[0]["rating"]==4.5
control(first,"rollback")
assert wait(first,"reversed")["preserved"]==1
j=enqueue(preview("\n".join(f"{name}-bulk-{i} 10" for i in range(900))))
control(j,"pause")
wait(j,"paused")
control(j,"resume")
control(j,"cancel")
wait(j,"cancelled")
control(j,"rollback")
wait(j,"reversed")
assert len(find())==1
for fmt in ("txt","json","csv"):
    assert name in s.get(url+"export/"+fmt).text
print("Session, CSRF, imports, conflict handling, rollback, bulk rating, revisions, job controls, exports passed")

