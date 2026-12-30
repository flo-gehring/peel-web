# Encrypted off-host backups

This guide is for an administrator of a PEEL-WEB VPS using the release archive and the monitoring overlay. It configures nightly backups to a dedicated Borg 1.x repository (for example a Hetzner Storage Box). Complete the [initial deployment](../docs/RELEASE_ABLAUF.md#3-vps-vorbereiten-und-aktualisieren) first. Docker must use normal local named volumes and a single backend instance. Run the initial backup during an agreed maintenance window.

## What is backed up

The script uses a cold capture of the MongoDB and SeaweedFS volumes, including SeaweedFS metadata, plus the active release directory, image digests and *the secret* .env.prod file. The temporary capture is readable only by root. Borg encrypts it before sending it off-host. Caddy certificates, Grafana state, Prometheus history and the ephemeral worker socket are not backed up; they can be recreated. Keep the backup configuration, SSH key, Borg key and passphrase in a separate secure recovery location. Do not lose the passphrase.

MongoDB can support online filesystem snapshots with the appropriate filesystem and journaling; SeaweedFS has separate metadata backup and data replication features. Neither guarantees a shared recovery point across the two stores. A coordinated disk snapshot could shorten the outage on a suitable host, but the portable implementation does not require LVM, ZFS or provider snapshots. A Storage Box snapshot alone cannot capture the live VPS's databases.

## First-time setup

1. Install Borg 1.2 or 1.4, Python 3 and SSH on the VPS (Debian: sudo apt install borgbackup python3 openssh-client). Verify borg --version. Reserve enough local disk space for a full copy of both data volumes; staging is not compressed. Ensure no additional writers access these volumes.
2. Deploy a release that includes the backup scripts and metrics exporter. From the deployment root (for example /opt/peel-web):

   ~~~sh
   sudo bash current/deploy/backup/setup.sh
   ~~~

   This installs root-owned scripts under /usr/local/lib/peel-backup, the systemd units, and a configuration template under /etc/peel-backup. It does not initialize a repository or start the timer. Re-run setup after installing a release with changed backup scripts; existing configuration is preserved.

3. Use a dedicated Storage Box account or sub-account for this repository. Enable SSH support. Generate a dedicated key:

   ~~~sh
   sudo ssh-keygen -t ed25519 -N '' -f /etc/peel-backup/ssh_key
   ~~~

   Authorize the public key on the Storage Box according to the provider's [SSH/Borg instructions](https://docs.hetzner.com/storage/storage-box/access/access-ssh-rsync-borg/). Verify the server's published host-key fingerprint and register the correct key in root's known_hosts before proceeding:

   ~~~sh
   sudo ssh -p 23 -i /etc/peel-backup/ssh_key uXXXXXX@uXXXXXX.your-storagebox.de
   ~~~

   Replace the account and host with the assigned values. Do not disable SSH host-key verification. The Storage Box's restricted shell need not provide an interactive Linux shell.

4. As root, edit /etc/peel-backup/backup.env. Set the actual absolute deployment root, repository URL, and a server Borg version compatible with the installed client (for example borg-1.4). Leave the default 7 daily, 4 weekly and 6 monthly archives unless a different policy is required. Generate a strong unique Borg passphrase and save it without a trailing blank line in /etc/peel-backup/passphrase (mode 0600, root-owned). Save a recovery copy independently of the VPS and Storage Box. The configuration is a root-only Bash file.

5. Initialize the repository **only if new**. Enter a root shell, load the trusted configuration, then initialize with encryption:

   ~~~sh
   sudo -i
   umask 077
   set -a
   . /etc/peel-backup/backup.env
   set +a
   borg init --encryption=repokey-blake2 "$BORG_REPO"
   borg key export "$BORG_REPO" /etc/peel-backup/recovery-key
   borg info "$BORG_REPO"
   exit
   ~~~

   Move a protected copy of the exported key into independent recovery storage along with the passphrase. For an existing encrypted repository, skip init and check access with borg info. Use a repository dedicated to this particular deployment, since retention selects archives by the peel-web- prefix.

6. Run and verify the first backup manually:

   ~~~sh
   sudo systemctl start peel-backup.service
   sudo journalctl -u peel-backup.service -n 100 --no-pager
   ~~~

   Expect the application to resume before Borg starts transferring data, then a completed encrypted archive and successful integrity check. Verify public sign-in, project access and a print job after recovery. In Grafana verify the backup metrics listed below. Once that succeeds, enable the nightly schedule:

   ~~~sh
   sudo systemctl enable --now peel-backup.timer
   systemctl list-timers peel-backup.timer
   ~~~

## Routine operation and failure handling

The timer runs at 03:00 in the server's configured timezone. A missed run can trigger shortly after the next boot. The backup takes the existing deploy.sh lock; do not run manual Compose updates or change configuration concurrently. It checks access to the encrypted repository before shutting down the application. Ingress stops first, and the script waits for two idle observations of the print executor. If the drain timeout expires, it restores ingress and aborts. It then stops the backend and both stores, requires clean store exits, copies their data into protected local staging and restarts the stack. Downtime depends on the print drain and local copy size; the remote transfer does not extend it.

Borg verifies the new archive's data before pruning only PEEL archives and compacting the repository. A complete capture is retained in the staging directory (default /var/lib/peel-backup/pending) if transfer, verification or pruning fails. The next invocation retries that archive before capturing a new one. Incomplete captures are discarded on a handled failure. If an abrupt power loss leaves an incomplete directory, examine the logs, restore the application if necessary using the active release's deploy command, then remove only that incomplete capture before retrying. Never delete live Docker volumes. Systemd timeout and normal signal handling attempt to restart the stack, but SIGKILL or loss of the server cannot be handled by the script.

Check logs with sudo journalctl -u peel-backup.service and retry with sudo systemctl start peel-backup.service. The dedicated repository is writable for pruning; a compromised VPS could delete backups too. Consider Storage Box snapshots with independent credentials or another independently protected copy. These backups do not protect against a complete VPS outage going unreported: use external uptime and backup-age monitoring when that matters.

Prometheus collects the following textfile metrics through a private node exporter:

| Metric | Meaning |
| --- | --- |
| peel_backup_last_success_seconds | Unix time of the last verified capture (0 until the first success). |
| peel_backup_failed | Whether the last captured run failed. |
| peel_backup_integrity_failed | Whether archive verification failed. |

Grafana alerts on failed backup/verification and on a verified capture older than 26 hours. Before the first run, there are no backup result metrics; a failed setup is visible in systemd. The exporter itself is monitored. All services are private; no firewall port is required.

## Recover on an isolated host

Use a separate Debian host or VM with Docker and Borg, the recovery credentials and enough local disk. Do not run these commands against the live deployment. Disable public ingress on the recovery host and prevent test email from reaching real users (use controlled SMTP credentials and a test hostname). Use the same Compose project name and compatible release images; log in to GHCR first if images are private.

Install the backup tools from a release archive on the recovery host with setup.sh (timer disabled). Restore the trusted backup configuration, root SSH key, known_hosts and passphrase. If necessary, import the exported Borg key. List archives as root:

~~~sh
sudo -i
set -a
. /etc/peel-backup/backup.env
set +a
borg list --short "$BORG_REPO"
exit
~~~

Extract the chosen archive into a **new** directory:

~~~sh
sudo /usr/local/lib/peel-backup/restore.sh peel-web-20270101T030000Z /opt/peel-recovery
~~~

Replace the example archive name with one from the list. The script only extracts files and checks expected paths; it does not overwrite existing volumes. On the isolated host, check that neither data volume exists, then create and populate fresh volumes. The following block aborts if either name already exists:

~~~sh
sudo bash -eu <<'SH'
for name in mongodb-data objects-data; do
  if docker volume inspect "peel-web_$name" >/dev/null 2>&1; then
    echo "Volume already exists: peel-web_$name" >&2
    exit 1
  fi
done
for name in mongodb-data objects-data; do
  docker volume create --label com.docker.compose.project=peel-web \
    --label "com.docker.compose.volume=$name" "peel-web_$name"
  target=$(docker volume inspect --format '{{.Mountpoint}}' "peel-web_$name")
  cp -a "/opt/peel-recovery/data/$name/." "$target/"
done
SH
~~~

The extracted release configuration under /opt/peel-recovery/release includes release.env and release.info. Protect the recovered .env.prod file, modify only ingress and mail/alert settings for the isolated rehearsal (retain database and object-store passwords), and restrict the host's network access. Start from the copied release using explicit paths:

~~~sh
cd /opt/peel-recovery
sudo docker compose -p peel-web \
  --env-file .env.prod --env-file release/release.env \
  -f release/compose.prod.yaml -f release/compose.monitoring.yaml up -d --wait
~~~

Verify sign-in with test mail, project membership, scripts, templates, and downloads of existing CSV and PDF files. Run a new print job. Record the archive timestamp, recovery duration and result; this is the restore acceptance test, not just an archive integrity check. Keep production credentials and recovered data private, and securely dispose of the isolated rehearsal when finished.
