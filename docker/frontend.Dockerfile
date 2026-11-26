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
RUN npm ci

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

# Copy custom Nginx configuration
COPY docker/nginx/default.conf /etc/nginx/conf.d/default.conf

# Copy runtime entrypoint script
COPY docker/docker-entrypoint.sh /docker-entrypoint.sh
RUN chmod +x /docker-entrypoint.sh

EXPOSE ${PORT}

ENTRYPOINT ["/docker-entrypoint.sh"]
CMD ["nginx", "-g", "daemon off;"]
