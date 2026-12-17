"""One-time, local OAuth authorization for an administrator's Dropbox app folder."""
import getpass
import json
import sys
import urllib.parse
import urllib.request


def main():
    if not (sys.stdin.isatty() and sys.stdout.isatty()):
        sys.exit("Run in a private interactive terminal without redirecting output.")
    key = input("App key: ").strip()
    secret = getpass.getpass("App secret: ").strip()
    query = urllib.parse.urlencode(dict(client_id=key, response_type="code",
                                        token_access_type="offline"))
    print("Open this address on your own device and authorize the app folder.")
    print("https://www.dropbox.com/oauth2/authorize?" + query)
    code = getpass.getpass("Single-use authorization code: ").strip()
    data = urllib.parse.urlencode(dict(code=code, grant_type="authorization_code",
                                       client_id=key, client_secret=secret)).encode()
    try:
        with urllib.request.urlopen("https://api.dropboxapi.com/oauth2/token",
                                    data=data, timeout=30) as response:
            token = json.load(response)["refresh_token"]
    except (OSError, KeyError, ValueError):
        sys.exit("Authorization failed. Check the app and request a fresh code.")
    print("Save this refresh token privately in your secret manager and clear the terminal.")
    print(token)


if __name__ == "__main__":
    main()
