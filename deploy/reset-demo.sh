#!/bin/sh
# Deletes all demo data. The backend creates the tables and the demo data again when it
# starts. The project name is fixed and the commands run inside this project's own
# PostgreSQL container, so no other database can be reached.
set -eu
cd "$(dirname "$0")"

compose() {
  docker compose --progress quiet -p steril-demo -f compose.yml "$@"
}

start_backend() {
  compose up -d --no-deps --no-recreate --wait --wait-timeout 180 backend
}

date
# The demo must come back even if the reset fails halfway.
trap start_backend EXIT
compose stop backend
compose exec -T postgres dropdb -U tracker --if-exists --force tracker
compose exec -T postgres createdb -U tracker tracker
trap - EXIT
start_backend
echo "The demo data was reset."
