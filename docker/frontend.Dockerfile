# syntax=docker/dockerfile:1
ARG NODE_IMAGE=node:22-alpine
ARG NGINX_IMAGE=nginx:alpine

# -------------------------------------------------------------
# Stage 1: Build Angular application
# -------------------------------------------------------------
FROM ${NODE_IMAGE} AS builder

WORKDIR /app

# Copy package manifests first for caching npm install
COPY frontend/package*.json ./
RUN npm ci --legacy-peer-deps

# Copy frontend source files
COPY frontend/ ./

# Build Angular production bundle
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
