# Run MangaVault on a free cloud VM

This guide is for a small, invite-only group. Your laptop only needs a browser and SSH. Docker, Spring Boot, React, MySQL and the HTTPS proxy run on one server. No Telegram bot or paid API is needed.

For options that start without payment information, see [student hosting and a browser-only trial](NO-CARD.md).

## 1. Protect the current library

In the running Codespace, open **Backup & Restore** and download a JSON export to your computer. Keep it private. Update the existing Codespace to the new version as described in the [README](README.md) and export again if you have saved bookmarks. Keep the old instance until you have verified the new one. Stop it between checks to save compute time.

A JSON export is for one library. For multiple existing readers or uploaded images, use the full SQL procedure below instead. Never put these files, SSH keys, tokens or passwords in Git, issues, screenshots or chat.

## 2. Choose the server

- Sign up at [Oracle Cloud Free Tier](https://www.oracle.com/cloud/free/). Check the [current limits](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm) and [verification requirements](https://www.oracle.com/cloud/free/faq/). A supported payment card is normally required. Use your home region.
- In **Compute → Instances → Create instance**, choose an Always Free eligible **VM.Standard.A1.Flex**, an Ubuntu 24.04 Arm image, **2 OCPUs**, **12 GB RAM** and a **50 GB boot volume**. This assumes your other instances consume none of the free A1 allowance. The published monthly limits are 1,500 OCPU hours and 9,000 GB hours across the tenancy. Use this as a starting point for 10–15 invited readers. Check actual memory and latency before expanding.
- Choose a public subnet with a route to an internet gateway and a public IPv4 address. Download the private SSH key once. Keep it safe. Check the cost estimate, networking charges and total free allowance before creating anything. Avoid paid upgrades, extra disks and paid load balancers. If you cannot verify a zero-cost setup, stop. If A1 is out of capacity try another availability domain in the home region or retry later.
- Allow inbound TCP 22 from your own IP only and TCP 80 and 443 for visitors in the VM's network security rules. Check both the subnet security list and any attached security groups. Keep 3306, 8080 and 8088 private. Leave the OS firewall enabled. Check its rules too if web traffic is blocked.
- In [DuckDNS](https://www.duckdns.org/), choose an available free subdomain and point it to this VM's public IPv4 address. Check that it resolves to the VM instead of your laptop. Update the record if the IP changes. No DuckDNS token is needed in this project.

## 3. Connect and install Docker

From a Linux or macOS terminal, substitute your real SSH key path and VM address. Windows users can run the ssh command from PowerShell using the path to their private key.

```sh
chmod 600 ~/Downloads/vault.key
ssh -i ~/Downloads/vault.key ubuntu@YOUR_VM_IP
```

Run the remaining commands inside that SSH session. Follow [Docker's official Ubuntu apt instructions](https://docs.docker.com/engine/install/ubuntu/#install-using-the-apt-repository) to install Docker Engine and the Compose plugin. Then run

```sh
sudo apt-get update
sudo apt-get install -y git python3
sudo docker version
sudo docker compose version
git clone https://github.com/S-Banerjee7/Manga-Library.git
cd Manga-Library
python3 scripts/init.py
read -r -p 'Your hostname without https:// or a trailing slash: ' domain
printf '\nDOMAIN=%s\n' "$domain" >> .env
getent ahostsv4 "$domain"
```

Check that the address matches your VM. Enter the hostname only, for example `your-vault.duckdns.org`. To correct a typing error, edit the DOMAIN line with `nano .env`. The initialization script generates three private passwords and leaves existing files untouched.

## 4. Start with HTTPS

For a full SQL migration, follow the section below **before** this step. For a single JSON library, continue here.

```sh
sudo docker compose -f docker-compose.yml -f hosting/compose.https.yml config -q
sudo docker compose -f docker-compose.yml -f hosting/compose.https.yml up -d --build --wait
sudo docker compose -f docker-compose.yml -f hosting/compose.https.yml ps
curl -fsSI "https://$domain/"
```

[Caddy](https://caddyserver.com/docs/automatic-https) obtains and renews the certificate. Both the DNS record and incoming web ports must work. Certificate issuance can take a few minutes. If the check fails, inspect the proxy logs with `sudo docker compose -f docker-compose.yml -f hosting/compose.https.yml logs --tail=60 https`. Always use both Compose files on the VM so secure cookies stay enabled.

Open the HTTPS URL and check for a valid certificate before signing in. Run `grep '^ADMIN_PASSWORD=' .env` privately on the server for the initial admin password. Sign in as **admin** and change it under **Profile**. Editing .env later does not change an existing account password.

For JSON migration, use **Backup & Restore**. Choose Restore for an empty library or Merge to add missing titles. Check the title count, a few decimal chapters, favorites and bookmarks. Verify that the data survives a restart. Add a separate login for each person under **Profile → Reader accounts**. Have each reader change their initial password. Test one second account before sharing the URL. Registration is closed. The server administrator controls the database.

## Full migration and maintenance

- For the complete database, run `bash scripts/backup.sh` on the original Docker host. Transfer the resulting SQL file privately to the new server, outside the checkout, for example as `~/vault.sql`. Before starting Spring on the **fresh** server, run `sudo docker compose up -d --wait mysql` and then `sudo bash scripts/restore.sh "$HOME/vault.sql"` from the checkout. Continue at step 4. The original user credentials apply. Skip the JSON restore.
- Make regular backups with `sudo bash scripts/backup.sh`. Keep encrypted copies off the VM, including a separate secure copy of .env. Practice recovery on a fresh instance. Free instances can be reclaimed for inactivity, and the database volume alone is not a backup.
- Before upgrades, back up and run `git pull --ff-only origin main` from the checkout. Repeat step 4 with both Compose files. Keep the OS, Docker and images patched. Never run `docker compose down -v` on the live instance.
- Use `sudo docker stats --no-stream` and `df -h` to check memory and disk use. Keep an eye on free-tier usage. The proxy limits sign-in attempts across the group. If several people get HTTP 429 at once, stagger sign-ins.
- With metadata enabled, Spring sends search terms, public IDs and cover requests to providers. They can rate-limit requests or omit details. The app keeps reading history and notes in MySQL. Do not expose database ports or make a Codespace port public.
