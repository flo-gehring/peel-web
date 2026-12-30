#!/usr/bin/env bash
# Offline deployment contract checks. The production Docker daemon is never used.
set -euo pipefail
repo_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT

# Compose config does not contact the daemon. Check both stacks with a
# synthetic literal password before replacing Docker with the offline mock.
if docker compose version >/dev/null 2>&1; then
  sed -E "s/=('')?$/=example/" "$repo_root/deploy/env.example" > "$tmp/mongo.env"
  python3 - "$tmp/mongo.env" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
path.write_text(path.read_text().replace(
    "PEEL_MONGO_APP_PASSWORD=example",
    "PEEL_MONGO_APP_PASSWORD='synthetic@:/?#[]%40+$!${literal} space'",
))
PY
  for mode in prod local; do
    files=(-f "$repo_root/compose.prod.yaml")
    if [[ $mode == local ]]; then files+=(-f "$repo_root/compose.local.yaml"); fi
    env -i PATH="$PATH" HOME="$HOME" docker compose --env-file "$tmp/mongo.env" \
      "${files[@]}" config --format json > "$tmp/mongo-$mode.json"
    python3 - "$tmp/mongo-$mode.json" <<'PY'
import json
import sys

with open(sys.argv[1]) as file:
    services = json.load(file)["services"]
backend = services["backend"]["environment"]
mongo = services["mongodb"]["environment"]
expected = "synthetic@:/?#[]%40+$!${literal} space"
# Compose versions may escape '$' when serializing the resolved model.
assert backend["PEEL_MONGO_APP_PASSWORD"] == mongo["PEEL_MONGO_APP_PASSWORD"]
assert backend["PEEL_MONGO_APP_PASSWORD"] in (expected, expected.replace("$", "$$"))
assert "SPRING_MONGODB_URI" not in backend
assert backend["SPRING_MONGODB_HOST"] == "mongodb"
assert backend["SPRING_MONGODB_DATABASE"] == mongo["MONGO_INITDB_DATABASE"] == "peel"
PY
  done
  echo "MongoDB Compose credential checks passed."
fi

mkdir "$tmp/host" "$tmp/bin" "$tmp/assets"
cp "$repo_root/deploy.sh" "$tmp/host/"
printf 'PEEL_CADDY_IMAGE=obsolete\nPEEL_BACKEND_IMAGE=obsolete\n' > "$tmp/host/.env.prod"
export MOCK_ASSET_DIR="$tmp/assets" MOCK_DOCKER_LOG="$tmp/docker.log"
touch "$MOCK_DOCKER_LOG"
cat > "$tmp/bin/gh" <<'EOF'
#!/usr/bin/env bash
set -eu
[[ $1 == release && $2 == download ]]
shift 3
while (( $# )); do
  case $1 in
    --repo) shift 2 ;;
    --pattern) asset=$2; shift 2 ;;
    --dir) dest=$2; shift 2 ;;
    *) exit 1 ;;
  esac
done
cp "$MOCK_ASSET_DIR/$asset" "$dest/"
EOF
cat > "$tmp/bin/docker" <<'EOF'
#!/usr/bin/env bash
set -eu
if [[ $1 == info ]]; then exit 0; fi
[[ $1 == compose && $2 == --project-name && $3 == peel-web ]]
shift 3
release_env=
while (( $# )); do
  case $1 in
    --project-directory|-f) shift 2 ;;
    --env-file) release_env=$2; shift 2 ;;
    *) break ;;
  esac
done
printf '%s\n' "$*" >> "$MOCK_DOCKER_LOG"
case $1 in
  config)
    if [[ $2 == --quiet ]]; then [[ ${MOCK_FAIL_CONFIG:-0} == 0 ]]
    else cut -d= -f2- "$release_env"; fi
    ;;
  pull) [[ ${MOCK_FAIL_PULL:-0} == 0 ]] ;;
  up) [[ ${MOCK_FAIL_UP:-0} == 0 ]] ;;
  ps) ;;
  *) exit 1 ;;
esac
EOF
chmod +x "$tmp/bin/"*
export PATH="$tmp/bin:$PATH"

make_release() {
  local tag=$1 migration=$2 fixture="$tmp/fixture-$1"
  mkdir "$fixture"
  cp "$repo_root/compose.prod.yaml" "$repo_root/compose.monitoring.yaml" "$fixture/"
  cp -r "$repo_root/deploy" "$fixture/"
  printf '%s\n' "$migration" > "$fixture/deploy/release-migration"
  printf 'owner/repo\n%s\n%040d\n' "$tag" 0 > "$fixture/release.info"
  printf 'PEEL_CADDY_IMAGE=ghcr.io/owner/peel-web-caddy@sha256:%064d\nPEEL_BACKEND_IMAGE=ghcr.io/owner/peel-web-backend@sha256:%064d\n' 0 1 > "$fixture/release.env"
  tar -czf "$tmp/assets/peel-web-deploy-$tag.tar.gz" -C "$fixture" .
}

run() { bash "$tmp/host/deploy.sh" owner/repo "$@"; }
make_release v1.0.0 none
make_release v1.1.0 none
make_release v1.2.0 manual

run v1.0.0
[[ $(readlink "$tmp/host/current") == releases/v1.0.0 ]]
[[ $(cat "$tmp/host/.env.prod") == $'PEEL_CADDY_IMAGE=obsolete\nPEEL_BACKEND_IMAGE=obsolete' ]]

if MOCK_FAIL_CONFIG=1 run v1.1.0; then exit 1; fi
if MOCK_FAIL_PULL=1 run v1.1.0; then exit 1; fi
if MOCK_FAIL_UP=1 run v1.1.0; then exit 1; fi
[[ $(readlink "$tmp/host/current") == releases/v1.0.0 ]]
run v1.1.0
[[ $(readlink "$tmp/host/current") == releases/v1.1.0 ]]

: > "$MOCK_DOCKER_LOG"
if run v1.2.0; then exit 1; fi
[[ ! -s $MOCK_DOCKER_LOG ]]
run v1.2.0 --migration-completed
[[ $(readlink "$tmp/host/current") == releases/v1.2.0 ]]

# A previously validated release can be selected again without downloading it.
rm "$MOCK_ASSET_DIR/peel-web-deploy-v1.0.0.tar.gz"
run v1.0.0
[[ $(readlink "$tmp/host/current") == releases/v1.0.0 ]]
echo 'Deployment contract checks passed.'
