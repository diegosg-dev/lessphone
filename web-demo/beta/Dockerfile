FROM node:22-alpine
WORKDIR /app
COPY server.mjs ./
COPY public ./public
USER 1000:1000
EXPOSE 8080
ENV PORT=8080 DATA_DIR=/data PUBLIC_DIR=/app/public
CMD ["node", "server.mjs"]
