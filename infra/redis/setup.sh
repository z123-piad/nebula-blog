#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
cfg="$HOME/.config/nebula-blog"
mkdir -p "$cfg"
if [[ ! -s $cfg/redis.env ]]; then printf 'NEBULA_REDIS_PASSWORD=%s\n' "$(openssl rand -hex 32)" >"$cfg/redis.env"; fi
source "$cfg/redis.env"
[[ $NEBULA_REDIS_PASSWORD =~ ^[0-9a-f]{64}$ ]]
# Bind-mounted file must be readable by the unprivileged Redis container user.
install -d -m 700 "$cfg/redis-private"
rm -f "$cfg/redis-private/redis.conf.new"
cat > "$cfg/redis-private/redis.conf.new" <<CONFIG
requirepass $NEBULA_REDIS_PASSWORD
maxmemory 96mb
maxmemory-policy noeviction
save ""
appendonly no
CONFIG
chmod 444 "$cfg/redis-private/redis.conf.new"
mv -f "$cfg/redis-private/redis.conf.new" "$cfg/redis-private/redis.conf"
docker compose up -d --wait redis
