# Backend setup research

## Conventions (backend/CLAUDE.md)
- Use ./mvnw, never system mvn. Java 25, JDK at /c/Users/Phone Myint/.jdks/openjdk-25.0.1.
- Business/service components: interface first, then impl.
- Prefer @ConfigurationProperties over @Value. Prefer NATIVE queries over JPQL.
- Validate endpoint params/path variables. No secrets in application.yaml: use a local profile.
- Clean, readable, commented at high level. "Lazy senior dev": YAGNI, smallest complete change, no speculative code;
  shortcuts get comment `shortcut: <limit>, <when to upgrade>`. Only change what is requested; ask before "good to update" extras.
- HELP.md: generated boilerplate; package is com.pm.price_watcher (hyphen invalid).
- docs/OVERVIEW.md: backend "not built yet"; will serve REST API + scheduled checks. docs/API.md = endpoints backend must serve; docs/DOMAIN_RULES.md = thresholds to reproduce.

## pom.xml
- Parent spring-boot-starter-parent 4.2.0; java.version 25; groupId com.pm, artifactId price-watcher 0.0.1-SNAPSHOT.
- Deps: spring-boot-starter-webmvc, lombok (optional, annotation processor configured in compiler plugin), spring-boot-starter-webmvc-test (test).
- NO data-jpa/jdbc/postgres/validation/flyway/telegram. Plugins: spring-boot-maven-plugin, maven-compiler-plugin.
- Maven wrapper 3.10.2 (wrapperVersion 3.3.4).
- src: main/java/com/pm/price_watcher/PriceWatcherApplication.java; resources/application.yaml (only spring.application.name: price-watcher);
  test PriceWatcherApplicationTests (@SpringBootTest contextLoads).

## Build
- PATH java = Corretto 17.0.10 (JAVA_HOME = ~/.jdks/corretto-17.0.10). With it `./mvnw -q -B clean verify` FAILS:
  "maven-compiler-plugin:3.16.0:compile ... Fatal error compiling: error: release version 25 not supported".
- With JAVA_HOME=C:/Users/Phone Myint/.jdks/openjdk-25.0.1 : BUILD SUCCESS (15.8s), 1 test passed, jar built. Deps download OK (network/.m2 fine).
- Also available JDKs in ~/.jdks: 1.8, 11, 17, 21(ms), 18, 23, 25.

## Postgres
- Docker container `my-postgres` (image postgres, PG 18.4) up, 0.0.0.0:5432->5432, POSTGRES_PASSWORD=postgres, user postgres. localhost:5432 TCP reachable.
- DB `price_watcher` ALREADY EXISTS (also lock_in, lock_in_v3, lock-in-v2, lock-in-v2-test, postgres).
- psql NOT on PATH, and C:\Program Files\PostgreSQL\18\bin does not exist (PATH entry is stale). Use `docker exec -e PGPASSWORD=postgres my-postgres psql -U postgres -d price_watcher -c "..."`.

## Telegram
- No Telegram library in pom. ~/.m2 has org/telegram/Bots (from other projects) — not a dependency here.
