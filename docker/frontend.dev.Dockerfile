FROM mirror.gcr.io/library/node:24-alpine

WORKDIR /build

EXPOSE 3000

ENV CHOKIDAR_USEPOLLING=true
ENV WATCHPACK_POLLING=true

COPY docker/frontend-dev-start.sh /usr/local/bin/frontend-dev-start.sh

CMD ["sh", "/usr/local/bin/frontend-dev-start.sh"]
