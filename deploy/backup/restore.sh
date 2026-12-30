#!/usr/bin/env bash
set -euo pipefail
umask 077
[[ $EUID == 0 && $# == 2 ]] || { echo "Usage (root, isolated recovery host): $0 ARCHIVE NEW_DIRECTORY" >&2; exit 1; }
archive=$1
destination=$2
[[ $archive =~ ^peel-web-[0-9]{8}T[0-9]{6}Z$ ]] || { echo 'Invalid archive name.' >&2; exit 1; }
set -a
source "${PEEL_BACKUP_CONFIG:-/etc/peel-backup/backup.env}"
set +a
: "${BORG_REPO:?}" "${BORG_PASSCOMMAND:?}"
[[ $(borg --version) =~ ^borg\ 1\.(2|4)\. ]] || { echo 'Borg 1.2 or 1.4 is required.' >&2; exit 1; }
# mkdir fails if the destination already exists. Never extract into live volumes.
mkdir -- "$destination"
(cd "$destination" && borg extract --numeric-ids "$BORG_REPO::$archive")
for path in .env.prod release/release.info release/release.env data/mongodb-data data/objects-data; do
  [[ -e $destination/$path ]] || { echo "Missing recovered path: $path" >&2; exit 1; }
done
printf 'Extracted %s to %s. Follow the isolated volume recovery steps in BACKUP_CONFIGURATION.md.\n' "$archive" "$destination"
