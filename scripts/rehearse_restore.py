"""Offline rehearsal. Requires a private terminal, JDK 21+ and a local Docker engine."""
from pathlib import Path
import argparse, os, re, secrets, subprocess, tempfile, time
from contextlib import contextmanager

decoder=Path(__file__).resolve().with_name("VaultArchive.java")
if not decoder.is_file():
    decoder=Path(__file__).resolve().parents[1]/"backend/src/main/java/com/mangavault/recovery/VaultArchive.java"
def inventory(path):
    expected={}
    with path.open("rb") as f:
        last=b""
        for line in f:
            last=line.strip()
            m=re.fullmatch(rb"-- `([a-zA-Z0-9_]+)` rows ([0-9]+)",last)
            if m:
                if m[1].decode() in expected: raise SystemExit("Repeated table in snapshot")
                expected[m[1].decode()]=int(m[2])
        if last!=b"-- MangaVault snapshot complete" or not {"accounts","entries","history","flyway_schema_history","telegram_links","artwork"}<=expected.keys():
            raise SystemExit("Incomplete snapshot or unsupported format. No SQL was executed.")
    return expected

@contextmanager
def database():
    # Refuse remote Docker contexts, including environment overrides.
    if os.environ.get("DOCKER_CONTEXT") and os.environ.get("DOCKER_HOST"):
        raise SystemExit("Ambiguous Docker target. Select one local context.")
    endpoint=os.environ.get("DOCKER_HOST") or subprocess.check_output(
        ["docker","context","inspect","--format","{{.Endpoints.docker.Host}}"],text=True).strip()
    if not endpoint.startswith(("unix://","npipe://")):
        raise SystemExit("Select a local Docker engine before running the rehearsal.")
    cid=subprocess.check_output(["docker","run","--rm","-d","--network","none","--name",
        "glypharyn-check-"+secrets.token_hex(6),"-e","MYSQL_ALLOW_EMPTY_PASSWORD=yes",
        "-e","MYSQL_DATABASE=rehearsal","--log-driver=none","mysql:8.4","--bind-address=127.0.0.1","--mysqlx=0"],text=True).strip()
    try:
        yield ["docker","exec","-i",cid,"mysql","--protocol=socket","-uroot","-N","-B","--default-character-set=utf8mb4","rehearsal"]
    finally:
        subprocess.run(["docker","rm","-fv",cid],check=True,stdout=subprocess.DEVNULL)

def smoke(db,image):
    # Share only the isolated loopback adapter. No published ports or external routes.
    password=secrets.token_hex(24)
    statements=("create user 'probe'@'%' identified by '"+password+"'; grant all on rehearsal.* to 'probe'@'%';")
    subprocess.run(db,input=statements.encode(),stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,check=True)
    app=subprocess.check_output(["docker","run","--pull=never","--rm","-d","--log-driver=none",
        "--network","container:"+db[3],"-e","SERVER_PORT=10000","-e","METADATA_ENABLED=false",
        "-e","DB_URL=jdbc:mysql://127.0.0.1:3306/rehearsal?allowPublicKeyRetrieval=true",
        "-e","DB_USER=probe","-e","DB_PASSWORD="+password,"-e","ADMIN_PASSWORD="+secrets.token_hex(24),
        image],text=True).strip()
    try:
        for _ in range(100):
            if subprocess.check_output(["docker","inspect","--format","{{.State.Running}}",app],text=True).strip()!="true":
                break
            try:
                def status(path):
                    cmd="exec 3<>/dev/tcp/127.0.0.1/10000 && printf 'GET "+path+" HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && head -n 1 <&3"
                    return subprocess.check_output(["docker","exec",db[3],"bash","-c",cmd],
                        text=True,timeout=6,stderr=subprocess.DEVNULL).split()[1]
                if status("/actuator/health")=="200" and status("/api/library")=="401":
                    print("Application health and anonymous access check passed.")
                    return
            except (subprocess.CalledProcessError,subprocess.TimeoutExpired,IndexError):
                pass
            time.sleep(2)
        raise SystemExit("Application health check failed. Do not migrate.")
    finally:
        subprocess.run(["docker","rm","-f",app],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)

def rehearse(snapshot,image=None):
    os.umask(0o077)
    with tempfile.TemporaryDirectory(prefix="glypharyn-",dir=Path.cwd()) as work:
        sql=Path(work)/"restore.sql"
        subprocess.run(["java",str(decoder),str(snapshot.resolve(strict=True)),str(sql)],check=True)
        expected=inventory(sql)
        with database() as db:
            def query(stmt):
                return subprocess.check_output(db+["-e",stmt],text=True,stderr=subprocess.DEVNULL).strip()
            for _ in range(150):
                try:
                    if query("select 1")=="1" and query("select count(*) from information_schema.tables where table_schema=database()")=="0":
                        # The initialization daemon can answer before the final server starts.
                        if subprocess.check_output(["docker","exec",db[3],"cat","/proc/1/comm"],text=True).strip()=="mysqld":
                            break
                except subprocess.CalledProcessError:
                    pass
                time.sleep(1)
            else:
                raise SystemExit("Temporary database did not start empty")
            with sql.open("rb") as data:
                if subprocess.run(db+["--binary-mode"],stdin=data,stderr=subprocess.DEVNULL,stdout=subprocess.DEVNULL).returncode:
                    raise SystemExit("Restore failed. Do not migrate.")
            restored=set(query("select table_name from information_schema.tables where table_schema=database() and table_type='BASE TABLE'").splitlines())
            if restored!=set(expected):
                raise SystemExit("Restored table inventory differs from snapshot")
            for table,count in sorted(expected.items()):
                actual=int(query("select count(*) from `"+table+"`"))
                if actual!=count:
                    raise SystemExit("Count mismatch in "+table)
                print(table,actual,"OK")
            if query("select count(*) from flyway_schema_history where success=0")!="0" or query("select count(*) from accounts where role='ADMIN' and not banned")=="0":
                raise SystemExit("Check migration history and administrator availability")
            version=query("select version from flyway_schema_history where version is not null order by installed_rank desc limit 1")
            print("Restored schema",version)
            if query("select count(*) from entries e left join accounts a on a.id=e.owner left join catalogue c on c.id=e.manga where a.id is null or (e.manga is not null and c.id is null)")!="0":
                raise SystemExit("Broken reader or series reference")
            for table in ("history","chapters","artwork","lily_tracking"):
                if query("select count(*) from "+table+" t left join entries e on e.id=t.entry_id where e.id is null")!="0":
                    raise SystemExit("Broken entry reference in "+table)
            query("select 1 from reading_sources limit 1")
            print("Reader, title, progress, artwork, tracking and view checks passed.")
            if image:
                if version!="20" or image!="glypharyn-rehearsal:v20":
                    raise SystemExit("This image check is for a V20 snapshot and the matching local V20 image only.")
                smoke(db,image)
                for table in ("entries","accounts","history","collection_names","chapters","artwork"):
                    if int(query("select count(*) from "+table))!=expected[table]:
                        raise SystemExit("Unexpected change during application startup in "+table)
            else:
                print("Database-only check. Application checks remain outstanding.")
            print("All recorded table counts match. Compare privately with the source inventory before cutover.")

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("archive",type=Path)
    parser.add_argument("--app-image",choices=["glypharyn-rehearsal:v20"])
    args=parser.parse_args()
    try:
        rehearse(args.archive,args.app_image)
    except (subprocess.CalledProcessError,FileNotFoundError):
        raise SystemExit("Rehearsal failed. Check the private terminal, JDK, Docker and archive. Do not migrate.")
