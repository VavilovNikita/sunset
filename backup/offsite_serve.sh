#!/usr/bin/env bash
# The only thing the hotel computer's SSH key may run on this server (a forced command in the
# authorized_keys of an account that can do nothing else - README.md, "The copy in the hotel").
# The hotel fetches the copies; the server cannot reach, change or delete what the hotel already has,
# so somebody who takes over the server does not get the hotel's copies too.
#
#   list           names of the encrypted copies in OFFSITE_DIR
#   get <name>     one of them, on stdout
#   confirm        "I have the newest ones and their checksums match": check_offsite_pull.sh on this
#                  server fails, and alerts, when that has not been said for too long
set -euo pipefail

OFFSITE_DIR="${OFFSITE_DIR:-/var/backups/sunsetbeach-offsite}"
OFFSITE_PULL_MARKER="${OFFSITE_PULL_MARKER:-/var/lib/sunsetbeach-offsite/last_pull}"

NAME_PATTERN='^(sunsetbeach|uploads)_[0-9]{8}_[0-9]{6}\.(dump\.gpg|globals\.sql\.gpg|tgz\.gpg|sha256)$'

read -r action name rest <<<"${SSH_ORIGINAL_COMMAND:-}" || true
case "$action" in
  list)
    find "$OFFSITE_DIR" -maxdepth 1 -type f -printf '%f\n' | { grep -E "$NAME_PATTERN" || true; } | sort
    ;;
  get)
    if [ -n "$rest" ] || ! [[ "$name" =~ $NAME_PATTERN ]]; then echo "refused" >&2; exit 1; fi
    cat -- "${OFFSITE_DIR}/${name}"
    ;;
  confirm)
    date '+%Y-%m-%d %H:%M:%S' > "$OFFSITE_PULL_MARKER"
    ;;
  *)
    echo "refused" >&2; exit 1
    ;;
esac
