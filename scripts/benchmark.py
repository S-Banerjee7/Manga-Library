"""Run only against an empty, disposable, metadata-disabled local database."""
import os, time, requests
from statistics import median
if os.getenv("TEST_DISPOSABLE") != "yes":
    raise SystemExit("Set TEST_DISPOSABLE=yes only on a throwaway instance")
s = requests.Session()
base = "http://127.0.0.1:" + str(int(os.getenv("BENCH_PORT","8090"))) + "/api/"
def call(path, data=None, method=None):
    r = s.request(method or ("GET" if data is None else "POST"),base+path,json=data,timeout=60)
    r.raise_for_status()
    return r.json() if r.content else None
s.headers["X-CSRF-TOKEN"] = call("session")["csrf"]
s.post(base+"login",data={"username":"admin","password":os.environ["ADMIN_PASSWORD"]}).raise_for_status()
s.headers["X-CSRF-TOKEN"] = call("session")["csrf"]
assert call("analytics")["total"] == 0
def job(number):
    return next(j for j in call("imports") if j["id"] == number)
def wait(number, state="done"):
    deadline = time.monotonic()+240
    while time.monotonic()<deadline:
        j = job(number)
        if j["state"]==state: return j
        time.sleep(.25)
    raise TimeoutError(job(number))
def action(number, name):
    call(f"imports/{number}/{name}",{})
start = time.monotonic()
rows = call("imports/preview",{"format":"txt","text":"\n".join(f"Series-{i} {i%999}" for i in range(10000))})
assert len(rows)==10000
parsed = time.monotonic()
number = call("imports",{"rows":rows,"policy":"keep"})
queued = time.monotonic()
print("preview",round(parsed-start,2),"enqueue",round(queued-parsed,2),flush=True)
samples=[]
while job(number)["state"]=="running":
    t=time.monotonic()
    call("library?size=24")
    samples.append(time.monotonic()-t)
    time.sleep(.75)
    if time.monotonic()-start>200: raise TimeoutError(job(number))
print("seconds",round(time.monotonic()-start,2),"median page ms",round(1000*median(samples),2),"polls",len(samples),job(number),flush=True)
assert call("analytics")["total"]==10000
entry=call("library?size=1")["rows"][0]
call("progress",[{"id":entry["id"],"revision":entry["revision"],"action":"set","label":"120.10"}])
action(number,"rollback")
assert wait(number,"reversed")["preserved"]==1
assert call("library")["total"]==1 and call("library")["rows"][0]["chapter"]=="120.10"
print("Rollback preserved the manual change")

