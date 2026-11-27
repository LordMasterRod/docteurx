# ─── Docteur X — frontend (pages statiques servies par nginx) ───
FROM nginx:1.27-alpine

# Port d'écoute : Render fournit $PORT ; 8080 par défaut en local.
ENV PORT=8080 \
    API_URL=""

# Modèle nginx (les variables ${PORT} sont remplacées au démarrage par l'image officielle)
COPY nginx.conf.template /etc/nginx/templates/default.conf.template
# Génère config.js à partir de API_URL à chaque démarrage
COPY docker-entrypoint.d/40-docteurx-config.sh /docker-entrypoint.d/40-docteurx-config.sh
RUN chmod +x /docker-entrypoint.d/40-docteurx-config.sh

COPY public/ /usr/share/nginx/html/

EXPOSE 8080
