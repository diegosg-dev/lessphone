# The website as a small static server on port 8080.
# Build it from the repository's top folder: docker build -f website.Dockerfile .
FROM joseluisq/static-web-server:2
COPY website /public
ENV SERVER_ROOT=/public SERVER_PORT=8080 SERVER_CACHE_CONTROL_HEADERS=false
EXPOSE 8080
