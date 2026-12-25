-- Database initialization (run once on container start)
-- All schema/table creation is handled by Liquibase

-- Extensions
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- Schema and privileges
CREATE SCHEMA IF NOT EXISTS designgen;
GRANT ALL PRIVILEGES ON SCHEMA designgen TO design;
ALTER ROLE design SET search_path TO designgen, public;