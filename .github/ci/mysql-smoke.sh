#!/usr/bin/env bash
set -euo pipefail

# Dedicated GitHub-hosted runner. No published ports or routes to provider APIs.
network=release-private
db=release-mysql
app=release-app
image=nyaysetu:verify
cleanup() {
  docker rm -fv "$app" "$db" >/dev/null 2>&1 || true
  docker network rm "$network" >/dev/null 2>&1 || true
}
docker network create --internal "$network"
trap cleanup EXIT
export MYSQL_DATABASE=release_ci MYSQL_USER=release_ci
MYSQL_PASSWORD=$(openssl rand -hex 32)
echo "::add-mask::$MYSQL_PASSWORD"
export MYSQL_PASSWORD
docker run -d --name "$db" --network "$network" \
  -e MYSQL_RANDOM_ROOT_PASSWORD=yes -e MYSQL_DATABASE -e MYSQL_USER -e MYSQL_PASSWORD \
  mysql:8.4.13@sha256:2eefa37102820b382a2655dd5f0d3c237dc9e7101881cf8606f0552b134676ac \
  --require-secure-transport=ON

sql() {
  docker exec "$db" sh -ec 'MYSQL_PWD="$MYSQL_PASSWORD" exec mysql --protocol=TCP \
    --host=127.0.0.1 --ssl-mode=REQUIRED --user="$MYSQL_USER" --database="$MYSQL_DATABASE" \
    --batch --skip-column-names --execute="$1"' sh "$1"
}
for attempt in {1..90}; do
  if sql 'SELECT 1' >/dev/null 2>&1; then break; fi
  sleep 2
done
version=$(sql 'SELECT VERSION()')
echo "MySQL server $version"
[[ ${version%%-*} == 8.4.13 ]]

export SPRING_DATASOURCE_PASSWORD="$MYSQL_PASSWORD"
docker run -d --name "$app" --network "$network" \
  -e PORT=8080 -e SPRING_DATASOURCE_PASSWORD -e SPRING_DATASOURCE_USERNAME="$MYSQL_USER" \
  -e "SPRING_DATASOURCE_URL=jdbc:mysql://$db:3306/$MYSQL_DATABASE?sslMode=REQUIRED&serverTimezone=UTC" \
  -e SPRING_FLYWAY_ENABLED=true -e SPRING_FLYWAY_BASELINE_ON_MIGRATE=false \
  -e SPRING_JPA_HIBERNATE_DDL_AUTO=validate -e KAFKA_ENABLED=false \
  -e ADMIN_EMAIL=admin@example.invalid -e CLERK_ISSUER=http://127.0.0.1:1 \
  -e CLERK_JWKS_URL=http://127.0.0.1:1/jwks "$image"

# Wait for the packaged application and its startup data initializer, not just a listening socket.
for attempt in {1..180}; do
  [[ $(docker inspect -f '{{.State.Running}}' "$app") == true ]] || break
  logs=$(docker logs "$app" 2>&1)
  if [[ $logs == *"Started NyayaSetuApplication"* && $logs == *"advocate records into database from classpath"* ]]; then
    break
  fi
  sleep 2
done
logs=$(docker logs "$app" 2>&1)
if [[ $logs != *"Started NyayaSetuApplication"* || $logs != *"advocate records into database from classpath"* || $logs == *"Application run failed"* ]]; then
  docker logs --tail 60 "$app"
  exit 1
fi
history=$(sql "SELECT GROUP_CONCAT(version ORDER BY installed_rank) FROM flyway_schema_history WHERE success=1 AND type='SQL' AND checksum IS NOT NULL")
[[ $history == '1,2,3,4,5,6,7,8,9,10' ]]
[[ $(sql 'SELECT COUNT(*) FROM flyway_schema_history WHERE success=0') == 0 ]]
echo "Validated Flyway versions $history and Hibernate startup"

# Reuse only the app network namespace. The probe runs outside the server process.
docker run --rm --network "container:$app" --entrypoint java \
  -v "$RUNNER_TEMP/probe:/probe:ro" "$image" \
  -Dloader.path=/probe/ -Dloader.main=com.nyaysetu.backend.booking.ReleaseProbe \
  -cp /app/app.jar org.springframework.boot.loader.launch.PropertiesLauncher http
