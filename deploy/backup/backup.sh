#!/usr/bin/env bash
set -euo pipefail
umask 077

fail() { printf 'Backup failed: %s\n' "$*" >&2; exit 1; }
[[ $EUID == 0 ]] || fail 'Run as root.'
config=${PEEL_BACKUP_CONFIG:-/etc/peel-backup/backup.env}
[[ -f $config ]] || fail "Missing $config."
# The configuration is trusted root-owned Bash, not a Compose env file.
set -a
source "$config"
set +a
: "${PEEL_DEPLOY_ROOT:?}" "${BORG_REPO:?}" "${BORG_PASSCOMMAND:?}"
state=${PEEL_BACKUP_STATE_DIR:-/var/lib/peel-backup}
drain=${PEEL_BACKUP_DRAIN_SECONDS:-900}
[[ $drain =~ ^[1-9][0-9]*$ ]] || fail 'Invalid drain timeout.'
root=$(realpath -e -- "$PEEL_DEPLOY_ROOT")
install -d -m 700 -- "$state"
state=$(realpath -e -- "$state")
pending="$state/pending"
[[ -f $root/.deploy.lock ]] || fail 'Missing deployment lock. Install a release using deploy.sh first.'
exec 9<"$root/.deploy.lock"
flock -n 9 || fail 'Another deployment or backup is in progress.'

volume_path() {
  local name=$1 path
  # Only the standard local Docker volume driver is supported.
  [[ $(docker volume inspect --format '{{.Driver}}' "$name") == local ]] || return 1
  path=$(docker volume inspect --format '{{.Mountpoint}}' "$name")
  [[ $path == /* && -d $path ]] || return 1
  printf '%s\n' "$path"
}
metrics=$(volume_path peel-web_backup-metrics) || fail 'Backup metrics volume is unavailable; deploy the monitoring overlay first.'
last_success=0
if [[ -f $metrics/peel-backup.prom ]]; then
  last_success=$(awk '$1 == "peel_backup_last_success_seconds" {print $2}' "$metrics/peel-backup.prom")
  [[ $last_success =~ ^[0-9]+$ ]] || last_success=0
fi
write_metrics() {
  local status=$1 integrity=$2 tmp
  tmp=$(mktemp "$metrics/.backup.XXXXXXXX") || return
  printf 'peel_backup_last_success_seconds %s\npeel_backup_failed %s\npeel_backup_integrity_failed %s\n' \
    "$last_success" "$status" "$integrity" > "$tmp" &&
    chmod 644 "$tmp" && mv -f -- "$tmp" "$metrics/peel-backup.prom"
}

stopped=0
capturing=0
integrity_failed=0
restart_services() {
  if (( stopped )); then
    compose up -d --wait --wait-timeout 180 || return 1
    stopped=0
  fi
}
cleanup() {
  local rc=$?
  trap - EXIT INT TERM
  if ! restart_services; then
    echo 'Service recovery failed; inspect Docker Compose immediately.' >&2
    rc=1
  fi
  if (( capturing )); then
    # A partial capture is not a recovery point.
    rm -rf -- "$pending" || rc=1
  fi
  if (( rc )); then write_metrics 1 "$integrity_failed" || true
  else write_metrics 0 0 || rc=1
  fi
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

release=$(realpath -e -- "$root/current")
[[ $(dirname -- "$release") == "$root/releases" && -f $release/release.info ]] || fail 'No valid active release.'
unset PEEL_CADDY_IMAGE PEEL_BACKEND_IMAGE
compose() {
  docker compose --project-name peel-web --project-directory "$release" \
    --env-file "$root/.env.prod" --env-file "$release/release.env" \
    -f "$release/compose.prod.yaml" -f "$release/compose.monitoring.yaml" "$@"
}
[[ $(borg --version) =~ ^borg\ 1\.(2|4)\. ]] || fail 'Borg 1.2 or 1.4 is required.'
# Never upload credentials to an unencrypted repository.
borg info --json "$BORG_REPO" | python3 -c 'import json,sys; sys.exit(0 if json.load(sys.stdin)["encryption"]["mode"] in ("repokey","repokey-blake2","keyfile","keyfile-blake2") else 1)' \
  || fail 'Cannot access an encrypted Borg repository; application was not stopped.'

upload_pending() {
  local archive archives
  [[ -f $pending/archive-name && -f $pending/capture-complete ]] || fail "Incomplete capture at $pending; inspect and remove it before retrying."
  read -r archive < "$pending/archive-name"
  [[ $archive =~ ^peel-web-[0-9]{8}T[0-9]{6}Z$ ]] || fail 'Invalid pending archive name.'
  archives=$(borg list --short "$BORG_REPO") || return 1
  if ! grep -Fxq "$archive" <<< "$archives"; then
    (cd "$pending" && borg create --stats "$BORG_REPO::$archive" release .env.prod data) || return 1
  fi
  # A retry after a failed transfer/check verifies the existing archive.
  if ! borg check --archives-only --verify-data "$BORG_REPO::$archive"; then
    integrity_failed=1
    return 1
  fi
  integrity_failed=0
  read -r last_success < "$pending/capture-complete"
  [[ $last_success =~ ^[0-9]+$ ]] || return 1
  borg prune --glob-archives 'peel-web-*' \
    --keep-daily "${BORG_KEEP_DAILY:-7}" --keep-weekly "${BORG_KEEP_WEEKLY:-4}" \
    --keep-monthly "${BORG_KEEP_MONTHLY:-6}" "$BORG_REPO" || return 1
  borg compact "$BORG_REPO" || return 1
  rm -rf -- "$pending"
}
# At most one complete local capture is retained; retry it before another outage.
if [[ -e $pending ]]; then upload_pending || fail 'Pending backup upload or verification failed.'; fi
compose config --quiet

for service in caddy backend worker mongodb objects; do
  id=$(compose ps -q "$service")
  [[ -n $id && $(docker inspect --format '{{.State.Running}}' "$id") == true ]] \
    || fail "$service is not running."
  [[ $(docker inspect --format '{{index .Config.Labels "com.docker.compose.project.working_dir"}}' "$id") == "$release" ]] \
    || fail "$service does not belong to the active release; check for a partial deployment."
done
mongo_id=$(compose ps -q mongodb)
objects_id=$(compose ps -q objects)
backend_id=$(compose ps -q backend)
[[ $(docker inspect --format '{{range .Mounts}}{{if eq .Destination "/data/db"}}{{.Name}}{{end}}{{end}}' "$mongo_id") == peel-web_mongodb-data ]] || fail 'Unexpected MongoDB mount.'
[[ $(docker inspect --format '{{range .Mounts}}{{if eq .Destination "/data"}}{{.Name}}{{end}}{{end}}' "$objects_id") == peel-web_objects-data ]] || fail 'Unexpected SeaweedFS mount.'
mongo_data=$(volume_path peel-web_mongodb-data) || fail 'Cannot read MongoDB volume.'
objects_data=$(volume_path peel-web_objects-data) || fail 'Cannot read SeaweedFS volume.'

mkdir -- "$pending"
capturing=1
mkdir -- "$pending/data"
cp -a -- "$release" "$pending/release"
cp -- "$root/.env.prod" "$pending/.env.prod"
chmod 600 "$pending/.env.prod"
printf 'Stopping public ingress and draining print jobs.\n'
stopped=1
compose stop -t 60 caddy
deadline=$((SECONDS + drain))
idle=0
while (( idle < 2 )); do
  (( SECONDS < deadline )) || fail 'Print job drain timed out.'
  # Spring's private metrics endpoint exposes the single print executor's active count.
  if compose exec -T backend curl --fail --silent --max-time 5 http://172.30.76.2:8081/actuator/prometheus |
    awk '$1 == "peel_print_active" && $2 == 0 {ok=1} END {exit !ok}'; then
    idle=$((idle + 1))
  else idle=0
  fi
  sleep 2
done
compose stop -t 120 backend
[[ $(docker inspect --format '{{.State.Running}}:{{.State.ExitCode}}:{{.State.OOMKilled}}' "$backend_id") =~ ^false:(0|143):false$ ]] \
  || fail 'Backend did not stop gracefully; cold backup aborted.'
compose stop -t 120 mongodb objects
for id in "$mongo_id" "$objects_id"; do
  [[ $(docker inspect --format '{{.State.Running}}:{{.State.ExitCode}}:{{.State.OOMKilled}}' "$id") == false:0:false ]] \
    || fail 'A data store did not stop cleanly; cold backup aborted.'
done
captured=$(date +%s)
archive="peel-web-$(date -u -d "@$captured" +%Y%m%dT%H%M%SZ)"
printf 'Capturing the stopped data volumes.\n'
cp -a --reflink=auto -- "$mongo_data" "$pending/data/mongodb-data"
cp -a --reflink=auto -- "$objects_data" "$pending/data/objects-data"
printf '%s\n' "$archive" > "$pending/archive-name"
printf '%s\n' "$captured" > "$pending/capture-complete"
capturing=0
restart_services || fail 'Could not restart application after capture.'
printf 'Application restarted. Uploading and verifying the encrypted archive.\n'
upload_pending || fail 'Backup upload or verification failed; local capture retained for retry.'
printf 'Backup complete: %s\n' "$archive"
