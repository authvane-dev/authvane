#!/bin/sh
# Renders the console runtime files from pristine templates on every container start.
# Executed by the official nginx entrypoint from /docker-entrypoint.d/.
set -eu

TEMPLATE_DIR=/opt/authvane
WEB_ROOT=/usr/share/nginx/html
DEV_CONNECT_SRC="connect-src 'self' http://localhost:8080;"

: "${FRONTEND_API_URL:?FRONTEND_API_URL must be set}"
FRONTEND_PRODUCTION="${FRONTEND_PRODUCTION:-false}"
AUTHVANE_TURNSTILE_SITE_KEY="${AUTHVANE_TURNSTILE_SITE_KEY:-}"

if ! printf '%s' "$FRONTEND_API_URL" | grep -Eq '^https?://[A-Za-z0-9.-]+(:[0-9]{1,5})?$'; then
  echo "FRONTEND_API_URL must be an origin such as https://auth-api.example.com (no path, no trailing slash)" >&2
  exit 1
fi

case "$FRONTEND_PRODUCTION" in
  true|false) ;;
  *)
    echo "FRONTEND_PRODUCTION must be true or false" >&2
    exit 1
    ;;
esac

if [ -n "$AUTHVANE_TURNSTILE_SITE_KEY" ] && ! printf '%s' "$AUTHVANE_TURNSTILE_SITE_KEY" | grep -Eq '^[A-Za-z0-9_-]{1,100}$'; then
  echo "AUTHVANE_TURNSTILE_SITE_KEY contains invalid characters" >&2
  exit 1
fi

if ! grep -Fq "$DEV_CONNECT_SRC" "$TEMPLATE_DIR/index.template.html"; then
  echo "index.html CSP no longer contains: $DEV_CONNECT_SRC" >&2
  exit 1
fi

export FRONTEND_API_URL FRONTEND_PRODUCTION AUTHVANE_TURNSTILE_SITE_KEY
envsubst '${FRONTEND_API_URL} ${FRONTEND_PRODUCTION} ${AUTHVANE_TURNSTILE_SITE_KEY}' \
  < "$TEMPLATE_DIR/env.template.js" > "$WEB_ROOT/env.js"

sed "s#$DEV_CONNECT_SRC#connect-src 'self' $FRONTEND_API_URL;#" \
  "$TEMPLATE_DIR/index.template.html" > "$WEB_ROOT/index.html"

echo "Console runtime configuration rendered for $FRONTEND_API_URL"
