#!/usr/bin/env bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
dir="$HOME/.config/nebula-blog/minio"
mkdir -p "$dir"
for name in key password; do
  if [[ ! -s "$dir/$name" ]]; then openssl rand -hex 16 > "$dir/$name"; fi
done
docker compose up -d --wait store
curl -fsS --retry 10 --retry-all-errors http://127.0.0.1:19000/minio/health/ready
