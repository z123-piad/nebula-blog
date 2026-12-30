#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
set -a
source "$HOME/.config/nebula-blog/postgres.env"
set +a
jars="$HOME/.m2/repository"
exec java --class-path "$jars/com/h2database/h2/2.3.232/h2-2.3.232.jar:$jars/org/postgresql/postgresql/42.7.7/postgresql-42.7.7.jar" Migrate.java "$@"
