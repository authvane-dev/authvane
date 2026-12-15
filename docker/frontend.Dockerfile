# syntax=docker/dockerfile:1
ARG NODE_IMAGE=node:22-alpine
ARG NGINX_IMAGE=nginx:alpine

# -------------------------------------------------------------
# Stage 1: Install dependencies and generate the API client
# -------------------------------------------------------------
FROM --platform=$BUILDPLATFORM ${NODE_IMAGE} AS source

# The OpenAPI generator CLI needs a Java runtime
RUN apk add --no-cache openjdk21-jre-headless

WORKDIR /app

COPY frontend/package*.json ./
RUN npm ci

COPY frontend/ ./

# openapitools.json reads the contract from ../contracts/openapi.json
COPY contracts/openapi.json /contracts/openapi.json
RUN npm run api:generate

# -------------------------------------------------------------
# Stage 2: Unit tests (built only with --target test)
# -------------------------------------------------------------
FROM source AS test

RUN npm test -- --watch=false

# -------------------------------------------------------------
# Stage 3: Build the Angular production bundle
# -------------------------------------------------------------
FROM source AS builder

RUN npm run build -- --configuration production

# -------------------------------------------------------------
# Stage 2: Serve static files with Nginx
# -------------------------------------------------------------
FROM ${NGINX_IMAGE} AS runner

ARG PORT=80

# Remove default Nginx welcome page
RUN rm -rf /usr/share/nginx/html/*

# Copy built browser bundle from builder stage
COPY --from=builder /app/dist/frontend/browser /usr/share/nginx/html

# Keep pristine runtime templates outside the web root so every start renders from scratch
RUN mkdir -p /opt/authvane \
    && mv /usr/share/nginx/html/index.html /opt/authvane/index.template.html \
    && mv /usr/share/nginx/html/env.template.js /opt/authvane/env.template.js \
    && rm -f /usr/share/nginx/html/env.js

# Copy custom Nginx configuration
COPY docker/nginx/default.conf /etc/nginx/conf.d/default.conf

# Runtime configuration hook, executed by the official nginx entrypoint
COPY docker/frontend-runtime-env.sh /docker-entrypoint.d/40-authvane-runtime-env.sh
RUN chmod +x /docker-entrypoint.d/40-authvane-runtime-env.sh

EXPOSE ${PORT}
