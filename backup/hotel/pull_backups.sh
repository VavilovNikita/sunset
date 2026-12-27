#!/usr/bin/env bash
# Runs on the hotel computer, not on the server: fetches the encrypted backup copies from the server
# (offsite_serve.sh is all its SSH key may run there), checks them and keeps its own generations.
#
# When the newest database and uploads copies are here, complete and fresh, it says so to the server;
# the server alerts when it has not heard that for more than a day. So no Telegram token is needed
# here, and this computer being switched off is noticed too.
#
# The copies are encrypted and the private key is not on this computer either.
set -euo pipefail

VPS="${VPS:?user@address of the server}"
SSH_KEY="${SSH_KEY:-/etc/sunset-backup/id_ed25519}"
KNOWN_HOSTS="${KNOWN_HOSTS:-/etc/sunset-backup/known_hosts}"
COPY_DIR="${COPY_DIR:-/var/backups/sunset-offsite}"
MAX_AGE_HOURS="${MAX_AGE_HOURS:-30}"
KEEP_DAYS="${KEEP_DAYS:-60}"
KEEP_MIN="${KEEP_MIN:-14}"

umask 077
mkdir -p "$COPY_DIR"

# One run at a time: a slow first fetch must not meet the next timer.
exec 9> "${COPY_DIR}/.lock"
flock -n 9 || { echo "another fetch is still running" >&2; exit 1; }

remote() {
  ssh -n -i "$SSH_KEY" -o IdentitiesOnly=yes -o BatchMode=yes -o ConnectTimeout=20 \
    -o ServerAliveInterval=15 -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$KNOWN_HOSTS" \
    "$VPS" "$@"
}

NAME_PATTERN='^(sunsetbeach|uploads)_[0-9]{8}_[0-9]{6}\.(dump\.gpg|globals\.sql\.gpg|tgz\.gpg|sha256)$'

listing="$(remote list)"
rm -f -- "${COPY_DIR:?}"/*.partial

# A run is taken as a whole and gets its .sha256 last, after the check: a run here without one is
# incomplete and is fetched again. A run already complete is never touched.
now="$(date +%s)"
failed=0
while read -r sum_name; do
  [[ "$sum_name" =~ $NAME_PATTERN ]] || continue
  run="${sum_name%.sha256}"
  if [ -f "${COPY_DIR}/${sum_name}" ]; then continue; fi
  # Older than what is kept here: it would be deleted again below.
  stamp="${run#*_}"
  if [ "$(date -d "${stamp:0:8}" +%s)" -lt $((now - KEEP_DAYS * 86400)) ]; then continue; fi

  if ! remote get "$sum_name" > "${COPY_DIR}/${sum_name}.partial"; then failed=1; continue; fi
  ok=1
  while read -r _ file; do
    if ! [[ "$file" =~ $NAME_PATTERN ]] || [[ "$file" != "$run".* ]]; then ok=0; break; fi
    if ! remote get "$file" > "${COPY_DIR}/${file}.partial"; then ok=0; break; fi
    mv "${COPY_DIR}/${file}.partial" "${COPY_DIR}/${file}"
  done < "${COPY_DIR}/${sum_name}.partial"
  if [ "$ok" -eq 1 ] && ( cd "$COPY_DIR" && sha256sum --status -c "${sum_name}.partial" ); then
    mv "${COPY_DIR}/${sum_name}.partial" "${COPY_DIR}/${sum_name}"
    echo "fetched ${run}"
  else
    echo "FAILED to fetch ${run}: it did not arrive whole or its checksum does not match" >&2
    rm -f -- "${COPY_DIR:?}/${run:?}".*
    failed=1
  fi
done < <(grep '\.sha256$' <<<"$listing" || true)

# Generations here: KEEP_DAYS days, and never fewer than KEEP_MIN, so a server that stopped making
# backups does not empty this folder.
for kind in sunsetbeach uploads; do
  kept=0
  while read -r sum; do
    kept=$((kept + 1))
    run="$(basename "${sum%.sha256}")"; stamp="${run#*_}"
    if [ "$kept" -gt "$KEEP_MIN" ] && [ "$(date -d "${stamp:0:8}" +%s)" -lt $((now - KEEP_DAYS * 86400)) ]; then
      echo "deleting ${run}: older than ${KEEP_DAYS} days"
      rm -f -- "${COPY_DIR:?}/${run:?}".*
    fi
  done < <(find "$COPY_DIR" -maxdepth 1 -name "${kind}_*.sha256" | sort -r)

  newest="$(find "$COPY_DIR" -maxdepth 1 -name "${kind}_*.sha256" -printf '%f\n' | sort | tail -n 1)"
  if [ -z "$newest" ]; then echo "NO COPY of ${kind} here" >&2; failed=1; continue; fi
  stamp="${newest#*_}"
  # The name carries the server's local time; TZ_SERVER says which, if this computer's differs.
  made="$(TZ="${TZ_SERVER:-Asia/Bangkok}" date -d "${stamp:0:8} ${stamp:9:2}:${stamp:11:2}:${stamp:13:2}" +%s)"
  if [ $((now - made)) -gt $((MAX_AGE_HOURS * 3600)) ]; then
    echo "STALE: the newest copy of ${kind} is ${newest%.sha256}" >&2; failed=1
  fi
done

[ "$failed" -eq 0 ] || exit 1
remote confirm
echo "OK: the newest copies are here and confirmed to the server"
