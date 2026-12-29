"""Anonymous GET probe. Reject redirects and HTML substitutes, even on 200."""
import argparse
import concurrent.futures
import time
import urllib.error
import urllib.parse
import urllib.request

class Direct(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None

checks = {
    "about.html": ("Glypharyn", 'href="/privacy.html"', "library"),
    "privacy.html": ("Glypharyn", "gmail.send", "deletion"),
    "terms.html": ("Glypharyn", 'href="/privacy.html"'),
    "google0ba1f8e18047e69f.html": ("google-site-verification: google0ba1f8e18047e69f.html",),
    "robots.txt": ("User-agent: *", "Allow: /about.html", "Allow: /privacy.html", "Disallow: /api/"),
    "api/library": (),
}
def probe(path):
    start=time.monotonic()
    try:
        with urllib.request.build_opener(Direct).open(origin+"/"+path,timeout=30) as r:
            content=r.read(512000).decode("utf-8")
            ok=path!="api/library" and r.status==200 and all(word.lower() in content.lower() for word in checks[path])
            if path=="robots.txt":
                ok=ok and r.headers.get_content_type()=="text/plain" and "Disallow: /" not in content.splitlines()
            status=r.status
    except urllib.error.HTTPError as exc:
        status=exc.code
        ok=path=="api/library" and status==401
    except (OSError, UnicodeError) as exc:
        status=type(exc).__name__
        ok=False
    print("PASS" if ok else "FAIL",path,status,round(time.monotonic()-start,2),"seconds")
    return ok

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("origin")
    origin=parser.parse_args().origin.rstrip("/")
    url=urllib.parse.urlsplit(origin)
    if url.path or url.username or url.query or url.fragment or not url.hostname or not (
        url.scheme=="https" or url.scheme=="http" and url.hostname in ("127.0.0.1","localhost")):
        parser.error("Use a bare HTTPS origin or local HTTP server")
    passed=True
    for run in range(2):
        with concurrent.futures.ThreadPoolExecutor(max_workers=3) as pool:
            results=list(pool.map(probe,checks))
            passed=passed and all(results)
    raise SystemExit(0 if passed else 1)
