#!/usr/bin/env bash
# Fails when the hotel computer has not confirmed for PULL_MAX_AGE_HOURS that it holds the newest copies
# (offsite_serve.sh, "confirm"): it is off, the tunnel is down, its disk is full or a checksum did
# not match. Run at 12:10 by offsite-pull-check.timer; its failure alerts (backup-alert@.service). The
# hotel confirms at 04:30, 07:30 and 10:30, so 20 hours means "not once this morning".
set -euo pipefail

OFFSITE_PULL_MARKER="${OFFSITE_PULL_MARKER:-/var/lib/sunsetbeach-offsite/last_pull}"
PULL_MAX_AGE_HOURS="${PULL_MAX_AGE_HOURS:-20}"

if [ ! -s "$OFFSITE_PULL_MARKER" ]; then
  echo "THE HOTEL HAS NEVER CONFIRMED A COPY (${OFFSITE_PULL_MARKER} is missing or empty)." >&2
  exit 2
fi
age_hours=$(( ($(date +%s) - $(stat -c %Y "$OFFSITE_PULL_MARKER")) / 3600 ))
if [ "$age_hours" -ge "$PULL_MAX_AGE_HOURS" ]; then
  echo "NO COPY IN THE HOTEL for ${age_hours}h (limit ${PULL_MAX_AGE_HOURS}h)." >&2
  exit 1
fi
echo "OK: the hotel confirmed its copies ${age_hours}h ago."
