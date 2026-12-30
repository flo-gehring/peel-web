#!/usr/bin/env bash
# Root-only isolated test: use a real local encrypted Borg repository, but
# replace Docker with an executable fixture. Never contact production Docker.
set -euo pipefail
[[ $EUID == 0 ]] || { echo 'Run test with sudo.' >&2; exit 1; }
here=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
export FIXTURE=$tmp REAL_BORG
REAL_BORG=$(command -v borg)
mkdir -p "$tmp/bin" "$tmp/root/releases/v1" "$tmp/metrics" "$tmp/mongo" "$tmp/objects"
ln -s releases/v1 "$tmp/root/current"
touch "$tmp/root/.deploy.lock" "$tmp/root/.env.prod"
printf 'fixture\n' > "$tmp/mongo/test"
printf 'object\n' > "$tmp/objects/test"
printf 'owner/repo\nv1\ncommit\n' > "$tmp/root/releases/v1/release.info"
touch "$tmp/root/releases/v1/release.env"
export PEEL_BACKUP_CONFIG="$tmp/config"
cat > "$tmp/config" <<EOF
PEEL_DEPLOY_ROOT=$tmp/root
PEEL_BACKUP_STATE_DIR=$tmp/state
BORG_REPO=$tmp/repository
BORG_PASSCOMMAND='printf fixture-secret'
BORG_CACHE_DIR=$tmp/cache
BORG_SECURITY_DIR=$tmp/security
EOF
set -a
source "$tmp/config"
set +a
"$REAL_BORG" init --encryption=repokey-blake2 "$BORG_REPO"
cat > "$tmp/bin/docker" <<'SH'
#!/usr/bin/env bash
set -eu
case "$1" in
  volume)
    if [[ $4 == *Driver* ]]; then echo local
    else
      case "$5" in
        peel-web_backup-metrics) echo "$FIXTURE/metrics";;
        peel-web_mongodb-data) echo "$FIXTURE/mongo";;
        peel-web_objects-data) echo "$FIXTURE/objects";;
        *) exit 1;;
      esac
    fi;;
  inspect)
    case "$3" in
      *ExitCode*)
        if [[ $4 == mongodb && ${FAIL_STORE:-0} == 1 ]]; then echo false:137:false
        else echo false:0:false; fi;;
      *Running*) echo true;;
      *working_dir*) echo "$FIXTURE/root/releases/v1";;
      *'/data/db'*) echo peel-web_mongodb-data;;
      *'/data'*) echo peel-web_objects-data;;
      *) exit 1;;
    esac;;
  compose)
    shift
    while [[ $1 == -* ]]; do shift 2; done
    printf 'compose %s\n' "$*" >> "$FIXTURE/events"
    case "$1" in
      config|stop|up) ;;
      ps) echo "$3";;
      exec) echo 'peel_print_active 0.0';;
      *) exit 1;;
    esac;;
  *) exit 1;;
esac
SH
cat > "$tmp/bin/borg" <<'SH'
#!/usr/bin/env bash
set -eu
printf 'borg %s\n' "$1" >> "$FIXTURE/events"
if [[ $1 == check && ${FAIL_CHECK:-0} == 1 ]]; then exit 2; fi
exec "$REAL_BORG" "$@"
SH
chmod +x "$tmp/bin/"*
export PATH="$tmp/bin:$PATH"

# A successful backup must restart before uploading and be readable by restore.
bash "$here/backup.sh"
grep -q '^peel_backup_failed 0$' "$tmp/metrics/peel-backup.prom"
first=$("$REAL_BORG" list --short "$BORG_REPO")
bash "$here/restore.sh" "$first" "$tmp/restored"
cmp "$tmp/mongo/test" "$tmp/restored/data/mongodb-data/test"
cmp "$tmp/objects/test" "$tmp/restored/data/objects-data/test"
[[ ! -e $tmp/state/pending ]]
python3 - "$tmp/events" <<'PY'
import sys
events = open(sys.argv[1]).read().splitlines()
assert events.index("compose stop -t 60 caddy") < events.index("compose stop -t 120 backend")
assert events.index("compose stop -t 120 backend") < events.index("compose stop -t 120 mongodb objects")
assert events.index("compose up -d --wait --wait-timeout 180") < events.index("borg create")
PY

# Failed verification retains a coherent local capture and reports failure.
if FAIL_CHECK=1 bash "$here/backup.sh"; then echo 'Expected verification failure' >&2; exit 1; fi
grep -q '^peel_backup_failed 1$' "$tmp/metrics/peel-backup.prom"
grep -q '^peel_backup_integrity_failed 1$' "$tmp/metrics/peel-backup.prom"
[[ -f $tmp/state/pending/capture-complete ]]
# The next run retries it before stopping ingress again.
: > "$tmp/events"
bash "$here/backup.sh"
python3 - "$tmp/events" <<'PY'
import sys
events = open(sys.argv[1]).read().splitlines()
assert events.index("borg check") < events.index("compose stop -t 60 caddy")
PY
[[ ! -e $tmp/state/pending ]]
grep -q '^peel_backup_failed 0$' "$tmp/metrics/peel-backup.prom"

# An unclean data-store shutdown must not create an archive; restart even then.
: > "$tmp/events"
if FAIL_STORE=1 bash "$here/backup.sh"; then echo 'Expected store shutdown failure' >&2; exit 1; fi
grep -q '^compose up -d --wait --wait-timeout 180$' "$tmp/events"
if grep -q '^borg create$' "$tmp/events"; then exit 1; fi
[[ ! -e $tmp/state/pending ]]
grep -q '^peel_backup_failed 1$' "$tmp/metrics/peel-backup.prom"
echo 'Backup and restore fixture passed.'
