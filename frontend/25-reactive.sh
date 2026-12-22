#!/bin/sh
set -eu
if [ "${MELONHUB_BACKEND_STRATEGY:-structured}" = fullpower ]; then
    sed -i '/set $identity_host /s/8080/8082/' /etc/nginx/conf.d/default.conf
fi

upstream="${MELONHUB_API_UPSTREAM:-melonhub-backend}"
case "$upstream" in
    ''|*[!a-zA-Z0-9_.-]*) echo "Invalid MelonHub upstream" >&2; exit 1 ;;
esac
sed -i "s/melonhub-backend:/$upstream:/g" /etc/nginx/conf.d/default.conf
