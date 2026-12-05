# Linux cloud container env (verified 2026-12-05)

- **JDK 25**: apt `openjdk-25-jdk-headless` (25.0.5.1, Ubuntu). `export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64`
  (JDK 21 is also installed; always set JAVA_HOME explicitly.) Reinstall if missing: `apt-get update && apt-get install -y openjdk-25-jdk-headless`.
  (api.adoptium.net / github releases are blocked by the proxy; apt works.)
- **Postgres 16** (apt cluster, not docker), localhost:5432, db `price_watcher`, postgres/postgres, schema applied.
  - Start / after container restart: `pg_ctlcluster 16 main start` (check: `pg_lsclusters`)
  - Re-apply schema (idempotent): `PGPASSWORD=postgres psql -h localhost -U postgres -d price_watcher -v ON_ERROR_STOP=1 -f backend/src/main/resources/db/schema.sql`
  - If the db is gone: `su postgres -c "psql -c \"ALTER USER postgres PASSWORD 'postgres';\" -c 'CREATE DATABASE price_watcher;'"` then apply schema.
- **Local profile**: `backend/config/application-local.yaml` (gitignored) created as a copy of the example (blank Telegram token).
- **mvnw** is committed without +x (mode 100644); run it via `bash mvnw` (or `chmod +x`, but that shows as a git mode change).
- **Build**: `cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw -B clean verify`
  → BUILD SUCCESS, 61 tests, 0 failures/errors/skips (~1 min). ERROR/WARN log lines during tests are expected (negative-path tests).
- **Run app**: `cd backend && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 bash mvnw spring-boot:run -Dspring-boot.run.profiles=local`
  → http://localhost:8080 ; smoke: `curl localhost:8080/api/items` → `200 []`. Stop: `pkill -f PriceWatcherApplication`.
