#!/usr/bin/env bash
# One Telegram message that a backup unit failed: notify_failure.sh <unit>. Started by systemd
# (OnFailure=backup-alert@%n.service). Always writes to the system log too; without a token that is
# all it does. The bot token is part of the request address, so the address is given to curl on
# stdin (not in the process list) and never printed, errors included.
set -euo pipefail

UNIT="${1:?unit name}"
ALERT_TELEGRAM_BOT_TOKEN="${ALERT_TELEGRAM_BOT_TOKEN:-}"
ALERT_TELEGRAM_CHAT_ID="${ALERT_TELEGRAM_CHAT_ID:-}"
ALERT_TELEGRAM_PROXY="${ALERT_TELEGRAM_PROXY:-}"
ALERT_TELEGRAM_API="${ALERT_TELEGRAM_API:-https://api.telegram.org}"

TEXT="Sunset backup problem: ${UNIT} failed on $(hostname). On the server: journalctl -u ${UNIT} -n 30"
logger -t sunsetbeach-backup -- "$TEXT" || true

if [ -z "$ALERT_TELEGRAM_BOT_TOKEN" ] || [ -z "$ALERT_TELEGRAM_CHAT_ID" ]; then
  echo "no Telegram message: ALERT_TELEGRAM_BOT_TOKEN or ALERT_TELEGRAM_CHAT_ID is not set" >&2
  exit 0
fi

send() {  # send [curl option]...
  curl -fsS -m 20 --retry 2 -o /dev/null "$@" \
    --data-urlencode "chat_id=${ALERT_TELEGRAM_CHAT_ID}" --data-urlencode "text=${TEXT}" \
    --config - 2>/dev/null <<<"url = \"${ALERT_TELEGRAM_API}/bot${ALERT_TELEGRAM_BOT_TOKEN}/sendMessage\""
}

# From this server api.telegram.org is sometimes unreachable directly while the hotel's proxy works,
# and the other way round when the tunnel is down.
if [ -n "$ALERT_TELEGRAM_PROXY" ] && send --proxy "$ALERT_TELEGRAM_PROXY"; then
  echo "sent through the proxy"
elif send --noproxy '*'; then
  echo "sent"
else
  echo "Telegram did not accept the message or could not be reached" >&2
  exit 1
fi
