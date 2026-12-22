FROM swr.cn-north-4.myhuaweicloud.com/oomall-javaee/nginx:stable-alpine

COPY dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

COPY 25-reactive.sh /docker-entrypoint.d/25-reactive.sh
RUN chmod +x /docker-entrypoint.d/25-reactive.sh
EXPOSE 80 8080
