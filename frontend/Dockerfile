# The built files are the same for every platform, so they are built without emulation.
FROM --platform=$BUILDPLATFORM node:22.24.0-alpine@sha256:83d923b3c7447fd998cbada9d918d67f64efc7375a104f4ce681f0e8cd496400 AS build
WORKDIR /build
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# Public on purpose: the login page shows it. Must match deploy/compose.yml.
ENV VITE_DEMO_PASSWORD=steril-demo
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.30.6-alpine@sha256:f5116ed4606f3eb015dd4a8e28cb9b351476dc0ad4bc6e9f93b19cec130cdf03
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/security-headers.conf /etc/nginx/security-headers.conf
COPY --from=build /build/dist /usr/share/nginx/html
EXPOSE 8080
