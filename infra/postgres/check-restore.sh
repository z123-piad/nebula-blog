#!/usr/bin/env bash
# Restore to a new disposable database and compare the five business tables plus revisions.
set -euo pipefail
archive=$(realpath "${1:?pass an absolute path to the pg_dump archive}")
cd "$(dirname "$0")"
db="check_restore_$(date +%s)_$$"
run=(docker compose exec -T db)
"${run[@]}" createdb -U postgres -O nebula_app "$db"
trap '"${run[@]}" dropdb -U postgres "$db"' EXIT
"${run[@]}" pg_restore --exit-on-error --single-transaction --no-owner --no-privileges -U nebula_app -d "$db" <"$archive"
for table in users articles comments categories friend_links article_revisions audit_events article_activity reader_preferences inbox_messages; do
  sql="SELECT count(*), md5(coalesce(string_agg(to_jsonb(t)::text,',' ORDER BY id),'')) FROM $table t"
  source_rows=$("${run[@]}" psql -U postgres -d nebula -XAtc "$sql")
  restored_rows=$("${run[@]}" psql -U postgres -d "$db" -XAtc "$sql")
  [[ $source_rows == "$restored_rows" ]] || { echo "$table differs from live data, check for intervening writes";exit 1; }
  echo "$table restored and compared: ${source_rows%%|*}"
done
