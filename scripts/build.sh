#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
(cd frontend && npm ci --no-audit --no-fund && npm run build)
(cd backend && sh ./mvnw clean verify)
cp backend/target/aeronexus-backend-1.0.0.jar AeroNexus.jar
