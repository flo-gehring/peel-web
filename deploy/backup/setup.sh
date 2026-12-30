#!/usr/bin/env bash
set -euo pipefail
umask 077
[[ $EUID == 0 ]] || { echo 'Run as root.' >&2; exit 1; }
source_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
install -d -m 700 /etc/peel-backup
install -d -m 755 /usr/local/lib/peel-backup
install -m 755 "$source_dir/backup.sh" "$source_dir/restore.sh" /usr/local/lib/peel-backup/
if [[ ! -e /etc/peel-backup/backup.env ]]; then
  install -m 600 "$source_dir/backup.env.example" /etc/peel-backup/backup.env
fi
install -m 644 "$source_dir/peel-backup.service" "$source_dir/peel-backup.timer" /etc/systemd/system/
systemctl daemon-reload
echo 'Backup files installed. Configure credentials, run an initial backup, then enable the timer; see BACKUP_CONFIGURATION.md.'
