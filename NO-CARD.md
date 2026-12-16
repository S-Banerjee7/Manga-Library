# Try MangaVault online without a payment card

Checked 16 December 2026. Free plans change. Check the plan screen before creating resources. Stop if signup requests payment details. No external host is required for a private Codespaces preview. Save a private JSON export before trying any host. Use disposable data until you have tested restart, restore and access controls.

For a single web service with an existing external MySQL database, see [Render and Enzonic](RENDER.md).

## For five occasional readers without an academic email

Start with the [Railway test below](#for-a-short-railway-test) and its included `*.up.railway.app` address. No academic account is required. Keep MySQL private. Check both services' usage and confirm how your volume will be retained after the trial before storing real data. A short local five-account test peaked around 286 MiB for Java alone, so a 256 MiB container is a poor fit. Limiting accounts alone cannot ensure free hosting.

If you already run a reachable server, [No-IP](https://www.noip.com/free) offers one free hostname with a 30-day confirmation requirement. It supplies DNS only. For an eligible student whose school does not issue email accounts, [GitHub Education](https://docs.github.com/en/education/about-github-education/github-education-for-students/apply-to-github-education-as-a-student) explains how to document that policy. Some schools require academic email verification.

## For an eligible student project

[Azure for Students India](https://azure.microsoft.com/en-in/free/students) offers eligible full-time university students USD 100 for 12 months with academic verification and no credit card. Select the student offer specifically. Check eligibility and permitted academic use. You may need to renew while still enrolled.

1. Create a small Ubuntu 24.04 LTS VM. Aim for at least 2 GB RAM for a trial and 4 GB when building locally on the VM. Check the price including disk, public IPv4 and transfer. USD 100 over a year averages only USD 8.33 per month. Keep the spending limit enabled.
2. Create an SSH key and allow SSH from your IP only. Follow [the server guide](HOSTING.md) from the firewall and DNS steps onward, using the administrator name chosen in Azure. Use the included Docker Compose and HTTPS configuration. Keep MySQL private.
3. For a free hostname choose [No-IP Free](https://www.noip.com/free) and point it to the VM address. Confirm it every 30 days. You can also use the DuckDNS instructions in the guide. These are subdomains. Neither includes compute.
4. Verify HTTPS, add a test reader, exercise a public metadata lookup and confirm that progress stays private. Test a full restore separately before inviting people. Deallocate unused VMs from the portal. Disks and reserved addresses can continue consuming credit.

## If you want your own domain

Eligible students can check [Namecheap Education](https://nc.me/faq) directly or via GitHub Education. The standard .me bundle is free for one year. Stick to just the free .me option. The [registration instructions](https://www.namecheap.com/support/knowledgebase/article.aspx/9687/35/how-to-register-a-domain-via-our-educational-promotion-at-ncme/) note that extra domains trigger a card request. Check the renewal price before claiming. Use DNS to point the domain to the server. GitHub Pages alone cannot run Spring Boot or MySQL.

## For a short Railway test

[Railway Free](https://docs.railway.com/pricing/free-plan) includes a hosted subdomain and supports a web service and [MySQL](https://docs.railway.com/databases/mysql) in the same project. The 30-day trial has a one-time USD 5 credit. The subsequent Free plan includes USD 5 of usage per month and limits each service to 0.5 GB RAM. There is one 0.5 GB volume. Services can sleep and can stop when credit runs out. A limited trial can restrict outgoing catalogue requests. Railway warns of deletion of trial volumes 30 days after credit expiry. Keep independent backups.

1. Create a project. Add MySQL, verify its persistent volume, keep networking private and leave the service name as `MySQL`. Use MySQL 8.4 for parity with Compose.
2. Add a service from this repository. Keep the root directory at the repository root. The root Dockerfile packages Vite assets with Spring Boot using the existing desktop Maven profile. No separate JavaScript server is needed.
3. Before deploying, set service variables using Railway's variable editor. Use the MySQL service references below. Generate a unique random password of 24–64 ASCII characters for `ADMIN_PASSWORD` in a password manager, and save it separately in that editor. Keep all values out of Git.

```dotenv
DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
DB_USER=${{MySQL.MYSQLUSER}}
DB_PASSWORD=${{MySQL.MYSQLPASSWORD}}
PORT=8080
METADATA_ENABLED=false
```

4. Deploy. Set the health check to `/actuator/health`. Under Networking generate an HTTPS domain on port 8080 for the web service only. Sign in as `admin` and add a synthetic title. Restart the service and verify persistence.
5. If the account permits outbound access, change `METADATA_ENABLED` to `true` and redeploy to test Discover, covers and release refresh. The compact Dockerfile pauses background polling after 120 seconds of inactivity and lets idle database connections close. Authenticated requests resume work. Active imports keep running. Compose defaults to continuous polling. Set VAULT_IDLE_SECONDS=0 to disable the pause. Open tabs, health checks and database traffic may still prevent sleep. Check the usage projection before importing a large list.

The compact image omits Nginx. Set VAULT_LOGIN_LIMIT=15 for an application-wide login budget per minute. Use it for temporary evaluation with test data. Prefer the full HTTPS stack for a group. Continuous free service is not guaranteed even for five readers. Personal JSON exports omit accounts, moderation data, shared comments and match undo snapshots. Keep an encrypted full MySQL backup outside the server for those.
