#!/bin/sh
# Runs once, when the PostgreSQL volume is empty. Each service gets its own database and two
# accounts: the owner runs migrations, the runtime account only gets what migrations grant.
set -eu

create_service_database() {
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
        -v database="$1" -v owner="$2" -v owner_password="$3" -v app="$4" -v app_password="$5" <<'SQL'
CREATE ROLE :"owner" LOGIN PASSWORD :'owner_password';
CREATE ROLE :"app" LOGIN PASSWORD :'app_password';
CREATE DATABASE :"database" OWNER :"owner";
REVOKE ALL ON DATABASE :"database" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"database" TO :"app";
SQL
}

create_service_database wallet_db \
    "$WALLET_DB_OWNER" "$WALLET_DB_OWNER_PASSWORD" "$WALLET_DB_USER" "$WALLET_DB_PASSWORD"
