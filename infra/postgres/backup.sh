#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
dir="$HOME/.local/share/nebula-blog/postgres-backups"
mkdir -p "$dir"
file="$dir/nebula-$(date +%Y%m%d-%H%M%S).dump"
trap 'rm -f "$file.partial"' EXIT
docker compose exec -T db pg_dump -U postgres -d nebula --format=custom >"$file.partial"
docker compose exec -T db pg_restore --list <"$file.partial" >/dev/null
mv "$file.partial" "$file"
mapfile -t files < <(find "$dir" -maxdepth 1 -type f -name 'nebula-????????-??????.dump' | sort -r)
for old in "${files[@]:14}"; do rm -- "$old"; done
printf 'PostgreSQL snapshot ready: %s\n' "$file"
