# Peel Web deployment

For updates to an existing VPS, follow the [release runbook](../docs/RELEASE_ABLAUF.md). See the [C4 architecture views](../docs/ARCHITEKTUR.md) for service responsibilities and dependencies.

Run these commands from the repository root. Docker Compose 2.24.4 or newer is needed for the local port override. Run one backend instance because sessions, the print executor and project locks are process-local. Run one worker instance per socket volume.

## Build the images

The [release workflow](../docs/RELEASE_ABLAUF.md#2-github-release-veröffentlichen) builds the handbook, frontend and backend and publishes the versioned deployment archive. For a local rehearsal, run `npm ci && npm run build` in the handbook directory first, then in the frontend directory, and build a single `peelserver-*.jar` into `peelserver/build/libs`. The local override builds the Docker images from those outputs. The [backend README](../peelserver/README.md#production) describes building with an adjacent Core checkout.

## Local rehearsal

After building the frontend and the JAR, copy `deploy/env.example` to `.env.local` and fill in three independent random hex passwords. Use these values for the other settings:

```dotenv
PEEL_HOST=localhost
PEEL_CADDY_IMAGE=peel-web-caddy:local
PEEL_BACKEND_IMAGE=peel-web-backend:local
PEEL_MAIL_FROM=noreply@peel.test
SPRING_MAIL_HOST=mailpit
SPRING_MAIL_PORT=1025
SPRING_MAIL_USERNAME=local
SPRING_MAIL_PASSWORD=local
```

Set `PEEL_GATE_USER` and `PEEL_GATE_PASSWORD_HASH` with a separate local test password as described under [Browser access](#browser-access).

The local override builds the two application images and binds Caddy and Mailpit to loopback. The backend runs with the `prod` and `compose-local` profiles. The local profile permits plain SMTP to Mailpit when the public origin is HTTPS on `localhost`. Session cookies use the production security settings.

```sh
docker compose --env-file .env.local -p peel-web-local -f compose.prod.yaml -f compose.local.yaml config --quiet
docker compose --env-file .env.local -p peel-web-local -f compose.prod.yaml -f compose.local.yaml up --build -d --wait
```

For HTTPS verification, create the `.deploy-local` directory and copy Caddy's local root certificate into it. You can import it into your browser or operating system trust store for the interactive login test.

```sh
docker compose --env-file .env.local -p peel-web-local -f compose.prod.yaml -f compose.local.yaml cp caddy:/data/caddy/pki/authorities/local/root.crt ./.deploy-local/caddy-root.crt
curl --cacert ./.deploy-local/caddy-root.crt -sS -D - -o /dev/null https://localhost/api/auth/csrf
curl --cacert ./.deploy-local/caddy-root.crt --user '<Caddy username>' --fail -sS -o /dev/null https://localhost/api/auth/csrf
```

The first request should return `401` with a Basic challenge and no `Set-Cookie`. The second prompts for the Caddy password and should succeed. On Windows use `curl.exe` and replace `/dev/null` with `NUL`. Open `https://localhost/login`, enter the Caddy credentials, request a link for the test address and open it from `http://localhost:8025`. Use the same Compose flags with `down` to stop the local stack and retain its volumes. The local stack uses the same host ports and app subnet as production, so run it separately from the production stack.

## Browser access

Choose a dedicated Caddy username and password. Generate the bcrypt hash interactively with `caddy hash-password`. If Caddy is available only through Docker, use `docker run --rm -it caddy:2.11-alpine caddy hash-password`. Set `PEEL_GATE_USER` to the username and put the hash in `PEEL_GATE_PASSWORD_HASH` in single quotes in `.env.local` or `.env.prod` so Compose preserves the dollar signs. The password itself belongs in your password manager.

Caddy challenges browser requests over HTTPS before serving the app or forwarding its session API. Peel then handles email-link sign-in and the session cookie. Peel logout ends that session. The browser may continue to reuse the Caddy credentials.

Token clients keep the same base URL and send their existing Bearer token. Caddy forwards Bearer requests on the method and path pairs configured for token access. Peel verifies the token and its project permissions. When adding a token endpoint, update the Caddy allowlist alongside `ApiTokenSecurityConfig`. [Caddy Basic Auth](https://caddyserver.com/docs/caddyfile/directives/basic_auth)

## VPS

The recommended production path is the [release archive runbook](../docs/RELEASE_ABLAUF.md#3-vps-vorbereiten-und-aktualisieren). Install `deploy.sh` once and keep `.env.prod` next to it. The script downloads the chosen release archive, applies its immutable image references, and starts the application and monitoring with the existing Compose project. No source checkout is required on the VPS.

For manual deployment without monitoring, the original Compose procedure remains available:

1. Point the public DNS hostname at the server. This Compose file binds Caddy to IPv4 by default. Publish an AAAA record only after configuring and verifying IPv6 ingress. Allow inbound TCP 80 and 443 for Caddy.
2. Copy `deploy/env.example` to `.env.prod`. Set the hostname without a scheme, verified mail sender, external SMTP credentials for STARTTLS, independent random passwords, the [Caddy username and hash](#browser-access), and the two application image references from the registry (prefer digests).
3. Restrict `.env.prod` to the deployment operator (`chmod 600 .env.prod`). Compose passes these credentials to the relevant containers through their environment. Keep Docker access restricted and use `config --quiet` when validating so values are omitted from the output.
4. Pull and start the production stack with the production file alone.

   ```sh
   docker compose --env-file .env.prod -f compose.prod.yaml config --quiet
   docker compose --env-file .env.prod -f compose.prod.yaml pull
   docker compose --env-file .env.prod -f compose.prod.yaml run --rm --no-deps caddy caddy validate --config /etc/caddy/Caddyfile
   docker compose --env-file .env.prod -f compose.prod.yaml up -d --wait
   ```

To activate the browser gate on an existing VPS or rotate its password, use the existing Compose project and overlay selection. Back up the current deployment configuration, set the new values in `.env.prod`, and validate the Compose and Caddy files with the commands above. Recreate only Caddy with `up -d --no-deps --force-recreate --wait caddy`. Use the [release checks](../docs/RELEASE_ABLAUF.md#4-neue-version-prüfen) after the brief interruption. To roll back, restore the saved Caddyfile, Compose file and environment, then recreate Caddy again.

MongoDB, SeaweedFS and the backend have no host ports. Caddy serves the Vue app and forwards `/api` to the backend, which trusts forwarded client IPs only from Caddy's fixed address. If you change the app subnet, update the Caddy address and the backend's proxy regex together.

The production backend checks for authenticated SMTP, required STARTTLS and SMTP server identity verification at startup. Caddy omits request URLs and headers from its error logs. Tomcat access logging is disabled. MongoDB disables sampling of completed slow operations, whose diagnostic entries can include document and query payloads.

MongoDB creates the app's `readWrite` account `peel` in the `peel` authentication database on first initialization of an empty volume. The local and production application stacks pass the same raw `PEEL_MONGO_APP_PASSWORD` to MongoDB initialization and to the backend, which supplies the password directly to the MongoDB driver. For non-hex passwords, use a literal single-quoted value in the Compose env file (escape an embedded single quote as `\'`); do not URI-encode it. Existing volumes keep their existing account and password. When updating a release, retain the matching value without resetting the volume. The backend health check verifies MongoDB access. Verify SMTP and object storage with a real sign-in and PDF print job.

## Backups and restore

Keep encrypted, off-host backups of MongoDB and the SeaweedFS data and metadata that hold the CSV and PDF objects. Keep the matching deployment configuration and a recovery copy of credentials and decryption keys outside the VPS. Preserve the Compose project name, release commit and image digests so you can recreate the deployment.

Plan one consistent recovery point for both stores. For a simple backup, pause writes and let running print jobs finish before capturing both stores. Use a storage-supported consistent backup method for each store. Restore into an isolated deployment and verify sign-in, project membership, saved files and downloads of both CSV and PDF data. Record backup frequency and the time and data loss observed during the restore rehearsal. The [beta checklist](../docs/RELEASE_TASKS.md#checks-before-public-launch) tracks completion.

For the first beta backup rehearsal, choose an encrypted backup destination outside the VPS, configure retention and schedule a backup job with a consistent MongoDB/SeaweedFS recovery point. Save the selected release directory (including `release.info` and `release.env`) and encrypted `.env.prod` alongside the data. Keep credentials and recovery keys separately accessible. The backup must report failure independently of the application SMTP service. Test the restore on an isolated host, using the same Compose project name and release, and record the time to recovery. Never mount restored volumes into the live deployment as part of a rehearsal. The backup destination, schedule, and actual restore require operator setup on the VPS and are not performed by `deploy.sh`.

### Proposed backup architecture

BorgBackup with a Hetzner Storage Box provides an off-host encrypted repository with deduplication and retention. Use a dedicated Storage Box account or sub-account with SSH access and the Borg service enabled (SSH port 23), a separate SSH key, and Borg repository encryption. Keep the encryption recovery key/passphrase outside the VPS and Storage Box. See [Hetzner's BorgBackup instructions](https://docs.hetzner.com/robot/storage-box/backup-with-borgbackup/).

For a small beta, start with a nightly maintenance window and a cold backup. First block incoming requests and allow running print jobs to finish. Stop all application writers, then stop MongoDB and SeaweedFS cleanly. Capture both named data volumes within this same quiescent window, preserving file ownership and permissions, by using supported volume backup or snapshot procedures. Restart the stores and the application even if the backup capture fails, and check readiness. Borg can upload the captured data and deployment configuration after service recovery. Store the local capture temporarily on protected storage and remove it only after confirming the archive is readable at the off-host destination. A first retention proposal is seven daily, four weekly and six monthly recovery points. Verify that the schedule and retention satisfy the operator's recovery objectives and available storage.

Restore a selected archive into fresh volumes on an isolated test host. Restore the matching configuration and image digests, start the services, then verify the database, project access, stored CSV/PDF files and new print jobs. Record the observed downtime and possible data loss. Confirm that the restore works with the separately stored encryption key and that a missed or failed backup is observable without relying on the production VPS's Grafana. This is a proposed operating procedure. It does not configure Borg, credentials or a backup timer.

## Monitoring

The release script always includes `compose.monitoring.yaml` to run private Grafana and Prometheus. Set the alert recipient and initial Grafana password in the same `.env.prod` used for Peel. Manual Compose deployments can omit the overlay. See the [VPS configuration reference](MONITORING_CONFIGURATION.md) for all files and variables, the SSH tunnel, test delivery and log lookup.

## Execution worker

Compose starts the backend and worker from the same image reference. Deploy and roll them back together. The backend authorizes requests, resolves project files, tracks print jobs and stores the PDF output. It sends PEEL execution, script analysis and block discovery, and PDF rendering to the worker through `/run/peel-worker/worker.sock`. The worker runs as UID 10002 with a read-only root filesystem, a temporary filesystem, no database or mail credentials, and no IP network connection.

Compose starts with 1.5 CPUs, 1 GiB RAM and 192 processes or threads for the worker. Set `PEEL_WORKER_CPUS` and `PEEL_WORKER_RAM` in the Compose environment to fit the VPS. For changes to the existing PEEL execution settings, pass the `PEEL_EXECUTION_*` environment variables to the worker service. The worker exits if a compute request exceeds 60 seconds, and Compose restarts it. Work in progress on that worker can fail during the restart.

Backend readiness checks MongoDB and is independent of the worker. During a worker outage, interactive compute requests return HTTP 503 and affected print jobs fail. Login and project access continue. To verify recovery on staging, stop the worker during a batch, check the failed status and project access, then start the worker and retry with a new print job. The socket volume is a small temporary filesystem shared by the two containers.
