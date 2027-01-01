# The built files are the same for every platform, so they are built without emulation.
FROM --platform=$BUILDPLATFORM node:22.24.0-alpine@sha256:83d923b3c7447fd998cbada9d918d67f64efc7375a104f4ce681f0e8cd496400 AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# Public on purpose: the login page shows it. Must match deploy/compose.yml.
ENV VITE_DEMO_PASSWORD=steril-demo
RUN npm run build

FROM nginx:1.30.9-alpine-slim@sha256:2192246648c6f5e77d39051cc572201eca0eb006a4bad0347eeab4768415b682
# Security fixes that are newer than the base image. Without root, nginx can only write
# to /tmp, so its process id file moves there.
RUN apk upgrade --no-cache \
    && sed -i -e '/^user /d' -e 's#^pid .*#pid /tmp/nginx.pid;#' /etc/nginx/nginx.conf
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.conf /etc/nginx/security-headers.conf
COPY --from=build /build/dist /usr/share/nginx/html
USER 101:101
EXPOSE 8080
