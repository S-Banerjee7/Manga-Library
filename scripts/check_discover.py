"""Exercise concurrent saves on a fresh, disposable server with metadata disabled."""
import os
from concurrent.futures import ThreadPoolExecutor
from secrets import token_hex
from threading import Barrier

import requests

if os.getenv("TEST_DISPOSABLE") != "yes":
    raise SystemExit("Requires a disposable server. See TESTING.md")
base = "http://127.0.0.1:" + str(int(os.getenv("API_PORT", "8080"))) + "/api/"
series = 9900990001
readers = 15
ready = Barrier(readers, timeout=40)


def login(username, password):
    session = requests.Session()

    def call(path, data=None, method=None):
        response = session.request(
            method or ("POST" if data is not None else "GET"),
            base + path, json=data, timeout=35,
        )
        response.raise_for_status()
        return response.json() if response.content else None

    session.headers["X-CSRF-TOKEN"] = call("session")["csrf"]
    response = session.post(base + "login", data=dict(username=username, password=password), timeout=30)
    assert response.status_code == 204
    session.headers["X-CSRF-TOKEN"] = call("session")["csrf"]
    return call


def check(person):
    i, username, password = person
    call = login(username, password)
    path = f"discover/{series}/"
    bookmark, favorite = bool(i % 2), bool(i % 3)
    assert not call(f"discover/cards?ids={series}")[0].get("entry")
    ready.wait()
    if bookmark:
        call(path + "mark", dict(kind="bookmark", value=True), "PUT")
    if favorite:
        call(path + "mark", dict(kind="favorite", value=True), "PUT")
    assert call("library")["total"] == 0
    entry = call(path + "add", {})
    assert entry == call(path + "add", {})
    revision = call(f"library/{entry}")["revision"]
    label = f"{i + 1}.5"
    call("progress", [dict(id=entry, revision=revision, action="set", label=label)])
    for _ in range(4):
        results = call("discover/feed?format=manhwa&q=Orchid")["cards"]
        card = next(x for x in results if x["comic"]["id"] == series)
        assert card["entry"]["id"] == entry and card["entry"]["chapter"] == label
        assert card["favorite"] == favorite and card["bookmark"] == bookmark
        assert len(call("discover/saved")) == int(bookmark)
    return entry


admin = login("admin", os.environ["ADMIN_PASSWORD"])
assert admin("library")["total"] == 0 and len(admin("admin/readers")) == 1
mark = dict(manga=series, source_title="Orchid Test", source_format="manhwa",
            source_genres="Action", source_tags="Maps", bookmark=True, favorite=True)
admin("restore", dict(version=4, entries=[], history=[], chapters=[], marks=[mark]))
people = []
for i in range(readers):
    name, password = "reader" + token_hex(4), token_hex(14)
    admin("admin/readers", dict(username=name, password=password))
    people.append((i, name, password))
with ThreadPoolExecutor(readers) as pool:
    assert len(set(pool.map(check, people))) == readers
assert admin("library")["total"] == 0
print("Concurrent Discover progress and saved state passed for 15 readers.")
