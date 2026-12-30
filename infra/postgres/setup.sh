#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
cfg="$HOME/.config/nebula-blog"
mkdir -p "$cfg"
if [[ ! -s $cfg/postgres-admin ]]; then openssl rand -hex 32 >"$cfg/postgres-admin"; fi
if [[ ! -s $cfg/postgres.env ]]; then printf 'NEBULA_PG_PASSWORD=%s\n' "$(openssl rand -hex 32)" >"$cfg/postgres.env"; fi
source "$cfg/postgres.env"
[[ $NEBULA_PG_PASSWORD =~ ^[a-f0-9]{64}$ ]]
docker compose up -d --wait db
sql=(docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U postgres -d nebula)
if [[ $("${sql[@]}" -Atc "select count(*) from pg_roles where rolname='nebula_app'") == 0 ]]; then
  printf "CREATE ROLE nebula_app LOGIN PASSWORD '%s';\n" "$NEBULA_PG_PASSWORD" | "${sql[@]}"
fi
"${sql[@]}" -c 'ALTER DATABASE nebula OWNER TO nebula_app;'
