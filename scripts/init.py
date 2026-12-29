from pathlib import Path
import secrets, os
base = Path(__file__).resolve().parents[1]
path = base / ".env"
data = (base / ".env.example").read_text()
for key in ("MYSQL_ROOT_PASSWORD","DB_PASSWORD","ADMIN_PASSWORD"):
    data = data.replace(key+"=\n",key+"="+secrets.token_hex(18)+"\n",1)
try:
    with os.fdopen(os.open(path,os.O_CREAT|os.O_WRONLY|os.O_EXCL,0o600),"w") as f:
        f.write(data)
    print("Created .env. Sign in as admin using ADMIN_PASSWORD from that file.")
except FileExistsError:
    print("Existing .env left unchanged.")
