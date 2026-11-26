#!/bin/sh
set -e

# Default values if not provided
FRONTEND_API_URL="${FRONTEND_API_URL:-http://localhost:8080}"
FRONTEND_PRODUCTION="${FRONTEND_PRODUCTION:-false}"

# Check if env.template.js exists and substitute env variables
if [ -f /usr/share/nginx/html/env.template.js ]; then
  envsubst '${FRONTEND_API_URL} ${FRONTEND_PRODUCTION}' < /usr/share/nginx/html/env.template.js > /usr/share/nginx/html/env.js
fi

# Execute the container's main process (passed via CMD)
exec "$@"
