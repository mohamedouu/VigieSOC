#!/bin/sh
# Crée les deux comptes PostgreSQL de VigieSOC et leurs schémas (ADR-003).
# Lancé une seule fois par l'image PostgreSQL, à la création de la base.
#   vigiesoc_migration : propriétaire des tables, utilisé seulement par Flyway
#   vigiesoc_app       : utilisé par l'application, sans droit d'administration
# Les droits de vigiesoc_app sont donnés table par table dans les migrations.
set -e

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<'SQL'
\getenv mdp_migration VIGIESOC_DB_MIGRATION_MOT_DE_PASSE
\getenv mdp_app VIGIESOC_DB_APP_MOT_DE_PASSE
\getenv base POSTGRES_DB

CREATE ROLE vigiesoc_migration LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'mdp_migration';
CREATE ROLE vigiesoc_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'mdp_app';

REVOKE ALL ON DATABASE :"base" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"base" TO vigiesoc_migration, vigiesoc_app;
REVOKE ALL ON SCHEMA public FROM PUBLIC;

CREATE SCHEMA app AUTHORIZATION vigiesoc_migration;
CREATE SCHEMA audit AUTHORIZATION vigiesoc_migration;
GRANT USAGE ON SCHEMA app, audit TO vigiesoc_app;
SQL
