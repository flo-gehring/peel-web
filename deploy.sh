#!/usr/bin/env bash
set -euo pipefail
umask 077

fail() {
  printf 'Deployment stopped: %s\n' "$*" >&2
  exit 1
}

[[ $# == 2 || ( $# == 3 && $3 == --migration-completed ) ]] \
  || fail "Usage: $0 OWNER/REPO RELEASE_TAG [--migration-completed]"
repository=$1
tag=$2
[[ $repository =~ ^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$ ]] || fail 'Invalid GitHub repository.'
[[ $tag =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$ ]] || fail 'Invalid release tag.'

# Run from the directory containing this script, independent of the caller's cwd.
root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
env_file="$root/.env.prod"
[[ -f $env_file ]] || fail "Missing $env_file. See deploy/env.example in the release archive."
[[ ! -e $root/current || -L $root/current ]] || fail 'current exists and is not a symbolic link.'
mkdir -p "$root/releases"

exec 9>"$root/.deploy.lock"
flock -n 9 || fail 'Another deployment is in progress.'
stage=$(mktemp -d "$root/.deploy.XXXXXXXX")
trap 'rm -rf -- "$stage"' EXIT

release_dir="$root/releases/$tag"
asset="peel-web-deploy-$tag.tar.gz"
if [[ ! -d $release_dir ]]; then
  gh release download "$tag" --repo "$repository" --pattern "$asset" --dir "$stage"
  mkdir "$stage/release"
  # Files in the release are public configuration and must remain readable by
  # non-root container users even though the operator's umask is restrictive.
  tar --extract --gzip --file "$stage/$asset" --directory "$stage/release" \
    --no-same-owner --same-permissions
  candidate="$stage/release"
else
  candidate="$release_dir"
fi

for file in compose.prod.yaml compose.monitoring.yaml deploy/Caddyfile deploy/mongo-init.js \
  deploy/monitoring/prometheus.yaml deploy/monitoring/grafana/dashboards/peel.json \
  deploy/release-migration release.env release.info; do
  [[ -f $candidate/$file ]] || fail "Missing or invalid release file: $file"
done
[[ -d $candidate/deploy/monitoring/grafana/provisioning ]] || fail 'Missing Grafana provisioning.'

mapfile -t release_info < "$candidate/release.info"
[[ ${#release_info[@]} == 3 && ${release_info[0],,} == "${repository,,}" && ${release_info[1]} == "$tag" \
    && ${release_info[2]} =~ ^[0-9a-f]{40}$ ]] || fail 'Release metadata does not match the requested repository/tag.'
case $(cat "$candidate/deploy/release-migration") in
  none) ;;
  manual)
    [[ ${3:-} == --migration-completed ]] \
      || fail 'Manual migration required. Follow the release notes, then use --migration-completed.'
    ;;
  *) fail 'Unknown migration requirement.' ;;
esac

mapfile -t image_refs < "$candidate/release.env"
[[ ${#image_refs[@]} == 2 ]] || fail 'Expected two image references in release.env.'
[[ ${image_refs[0]} =~ ^PEEL_CADDY_IMAGE=ghcr\.io/[^[:space:]@]+/peel-web-caddy@sha256:[0-9a-f]{64}$ ]] \
  || fail 'Invalid Caddy image digest.'
[[ ${image_refs[1]} =~ ^PEEL_BACKEND_IMAGE=ghcr\.io/[^[:space:]@]+/peel-web-backend@sha256:[0-9a-f]{64}$ ]] \
  || fail 'Invalid backend image digest.'

# Pin the release directory before creating bind mounts, and retain it if an
# update fails after Compose starts. Never move a mounted release directory.
if [[ $candidate != "$release_dir" ]]; then
  mv -- "$candidate" "$release_dir"
fi

docker_command=(docker)
if ! docker info >/dev/null 2>&1; then
  docker_command=(sudo docker)
fi
# Shell variables take precedence over env files. The release owns both images.
unset PEEL_CADDY_IMAGE PEEL_BACKEND_IMAGE
compose() {
  "${docker_command[@]}" compose --project-name peel-web --project-directory "$release_dir" \
    --env-file "$env_file" --env-file "$release_dir/release.env" \
    -f "$release_dir/compose.prod.yaml" -f "$release_dir/compose.monitoring.yaml" "$@"
}

compose config --quiet
images=$(compose config --images)
grep -Fxq "${image_refs[0]#*=}" <<< "$images" || fail 'Compose is not using the selected Caddy digest.'
grep -Fxq "${image_refs[1]#*=}" <<< "$images" || fail 'Compose is not using the selected backend digest.'
printf 'Deploying %s %s (commit %s)\n' "$repository" "$tag" "${release_info[2]}"
compose pull
if ! compose up -d --wait --wait-timeout 180; then
  printf 'An update may be partially applied. Inspect the services or redeploy a compatible prior release.\n' >&2
  compose ps || true
  exit 1
fi

ln -s "releases/$tag" "$stage/current"
mv -Tf -- "$stage/current" "$root/current"
compose ps
printf 'Deployment healthy. Active release: %s\n' "$tag"
