FROM busybox:1.37
COPY index.html favicon.svg /www/
COPY screens /www/screens
USER 1000:1000
EXPOSE 8080
CMD ["httpd", "-f", "-p", "8080", "-h", "/www"]
