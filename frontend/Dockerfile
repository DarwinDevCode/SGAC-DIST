# Cliente web compilado y servido por Nginx, que además recibe las solicitudes a la API. Contexto: la raíz del repositorio.
FROM node:22-alpine AS compilacion
WORKDIR /codigo
COPY frontend/package.json frontend/package-lock.json frontend/.npmrc ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM nginx:1.30.9-alpine
COPY infra/web/ /etc/nginx/sgac/
COPY --from=compilacion /codigo/dist/sgac/browser /usr/share/nginx/html
USER nginx
EXPOSE 8080 8443
HEALTHCHECK --interval=10s --timeout=3s --retries=6 CMD wget -q -O /dev/null http://127.0.0.1:8080/salud || exit 1
CMD ["sh", "-c", "envsubst '$PUERTO_HTTPS' < /etc/nginx/sgac/nginx.conf > /tmp/nginx.conf && exec nginx -c /tmp/nginx.conf -g 'daemon off;'"]
