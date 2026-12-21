#!/bin/sh
set -eu
if [ "${MELONHUB_BACKEND_STRATEGY:-structured}" = fullpower ]; then
    sed -i '/set $identity_host /s/8080/8082/' /etc/nginx/conf.d/default.conf
fi
