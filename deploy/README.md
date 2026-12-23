# Peel Web deployment

Run these commands from the repository root. Docker Compose 2.24.4 or newer is needed for the local port override. Keep one backend instance because sessions, the print executor and project locks are process-local.

## Build the images

Run `npm ci` and `npm run build` in `handbook/`, then run the same commands in `frontend/`. The handbook build writes to `frontend/public/hilfe` so Vite includes it in the frontend image. Set `PEEL_CORE_VERSION` and `PEEL_WEB_VERSION` for the handbook build to match the release.

In `peelserver/`, run `./gradlew clean bootJar -PpeelVersion=0.1.0-beta -PpeelRepositoryUrl=https://maven.pkg.github.com/flo-gehring/peel -PreleaseVersion=<app-version>` (use `gradlew.bat` on Windows). See the [backend README](../peelserver/README.md#production) for Maven package credentials and the local Core build option.

For a release, package these outputs in CI or on a build machine. Use the following build inputs and push the images to your registry. The backend context must contain exactly one `peelserver-*.jar` from `bootJar`.

```sh
docker build -f deploy/Caddy.Dockerfile -t <registry>/peel-web-caddy:<app-version> frontend/dist
docker build -f deploy/Backend.Dockerfile -t <registry>/peel-web-backend:<app-version> peelserver/build/libs
```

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

The local override builds the two application images, binds Caddy and Mailpit to loopback, and uses plain SMTP inside the Compose network. The backend still runs with its `prod` profile and secure session cookies.

```sh
docker compose --env-file .env.local -p peel-web-local -f compose.prod.yaml -f compose.local.yaml config --quiet
docker compose --env-file .env.local -p peel-web-local -f compose.prod.yaml -f compose.local.yaml up --build -d --wait
```

For HTTPS verification, create the `.deploy-local` directory and copy Caddy's local root certificate into it. You can import it into your browser or operating system trust store for the interactive login test.

```sh
docker compose --env-file .env.local -p peel-web-local -f compose.prod.yaml -f compose.local.yaml cp caddy:/data/caddy/pki/authorities/local/root.crt ./.deploy-local/caddy-root.crt
curl --cacert ./.deploy-local/caddy-root.crt https://localhost/api/auth/csrf
```

On Windows use `curl.exe`. Open `https://localhost/login`, request a link for the test address and open it from `http://localhost:8025`. Use the same Compose flags with `down` to stop the local stack and retain its volumes. The local stack uses the same host ports and app subnet as production, so run it separately from the production stack.

## VPS

1. Point the public DNS hostname at the server. This Compose file binds Caddy to IPv4 by default. Publish an AAAA record only after configuring and verifying IPv6 ingress. Allow inbound TCP 80 and 443 for Caddy.
2. Copy `deploy/env.example` to `.env.prod`. Set the hostname without a scheme, verified mail sender, external SMTP credentials for STARTTLS, independent random passwords, and the two application image references from the registry (prefer digests).
3. Restrict `.env.prod` to the deployment operator (`chmod 600 .env.prod`). Compose passes these credentials to the relevant containers through their environment. Keep Docker access restricted and use `config --quiet` when validating so values are omitted from the output.
4. Pull and start the production stack with the production file alone.

   ```sh
   docker compose --env-file .env.prod -f compose.prod.yaml config --quiet
   docker compose --env-file .env.prod -f compose.prod.yaml pull
   docker compose --env-file .env.prod -f compose.prod.yaml up -d --wait
   ```

MongoDB, SeaweedFS and the backend have no host ports. Caddy serves the Vue app and forwards `/api` to the backend, which trusts forwarded client IPs only from Caddy's fixed address. If you change the app subnet, update the Caddy address and the backend's proxy regex together.

MongoDB creates the app's `readWrite` account on first initialization of an empty volume. To rotate the app password, change it in MongoDB before recreating the backend with the new value. The database and object store use named volumes. Keep off-host backups and rehearse recovery before public launch. The health check verifies MongoDB access. Verify SMTP and object storage with a real sign-in and PDF print job.
