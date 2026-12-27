#!/usr/bin/env bash
# Puts GPG-encrypted copies of one finished backup where they can leave the server. Called by
# pg_backup.sh and uploads_backup.sh after their own local backup is complete, never by hand.
#
#   offsite_mirror.sh <directory of the backup> <run name> <file>...
#   offsite_mirror.sh /var/backups/sunsetbeach uploads_20261227_172743 uploads_20261227_172743.tgz
#
# Nothing unencrypted is ever copied: the dump holds guests' personal data and the uploads hold
# medical certificates. Without GPG_RECIPIENT this refuses and fails, so the backup's unit fails and
# alerts, while the local backup it was called for is already safe.
#
# A copy is <file>.gpg for each file plus <run name>.sha256 over the .gpg files, so it can be checked
# without the private key. The .sha256 is written last: a copy without one is not complete.
#
# A script of its own, not a function in the callers: a failure inside a bash function ends the
# caller without its ERR trap, and the trap is what reports it.
set -euo pipefail

SOURCE_DIR="$1"; RUN_NAME="$2"; shift 2

OFFSITE_DIR="${OFFSITE_DIR:-}"
RCLONE_REMOTE="${RCLONE_REMOTE:-}"
GPG_RECIPIENT="${GPG_RECIPIENT:-}"
# Group allowed to read OFFSITE_DIR: the account the hotel computer fetches the copies with
# (offsite_serve.sh). Empty: only the owner reads it.
OFFSITE_GROUP="${OFFSITE_GROUP:-}"

if [ -z "$OFFSITE_DIR" ] && [ -z "$RCLONE_REMOTE" ]; then exit 0; fi

if [ -z "$GPG_RECIPIENT" ]; then
  echo "offsite copy refused: GPG_RECIPIENT is not set, and the backup contains guests' personal data and medical certificates" >&2
  exit 1
fi

umask 077
work="$(mktemp -d "${SOURCE_DIR}/.offsite.XXXXXX")"
trap 'rm -rf -- "${work:?}"' EXIT

encrypted=()
for file in "$@"; do
  gpg --batch --yes --trust-model always -r "$GPG_RECIPIENT" \
    --output "${work}/${file}.gpg" --encrypt "${SOURCE_DIR}/${file}"
  encrypted+=("${file}.gpg")
done
( cd "$work" && sha256sum "${encrypted[@]}" > "${RUN_NAME}.sha256" )

if [ -n "$OFFSITE_DIR" ]; then
  mkdir -p "$OFFSITE_DIR"
  if [ -n "$OFFSITE_GROUP" ]; then
    chgrp "$OFFSITE_GROUP" "$OFFSITE_DIR"; chmod 750 "$OFFSITE_DIR"
    ( cd "$work" && chgrp "$OFFSITE_GROUP" -- * && chmod 640 -- * )
  fi
  for file in "${encrypted[@]}" "${RUN_NAME}.sha256"; do
    cp -p "${work}/${file}" "${OFFSITE_DIR}/${file}.partial"
    mv "${OFFSITE_DIR}/${file}.partial" "${OFFSITE_DIR}/${file}"
  done
fi

if [ -n "$RCLONE_REMOTE" ]; then
  rclone copy "$work" "$RCLONE_REMOTE"
fi
