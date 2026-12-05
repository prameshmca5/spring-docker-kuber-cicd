#!/bin/bash
# SonarQube analysis + quality gate for the given components, one Sonar
# project each (banking-<component>), so every service has its own dashboard.
#
#   ./scripts/sonar-scan.sh api-gateway payment-service react-frontend
#
# Backend modules: analysed with the Sonar Maven plugin (-f <module>/pom.xml;
#   it rejects -pl: "session does not declare a top level project"); run after
#   ./mvnw verify for those modules (it needs target/classes, test results and
#   JaCoCo's target/site/jacoco/jacoco.xml for coverage).
# react-frontend: analysed with sonar-scanner (brew install sonar-scanner;
#   the JS/TS analyser needs Node.js); run after `npm run test:coverage`
#   (Vitest), whose react-frontend/coverage/lcov.info gives the coverage.
# Each analysis waits for SonarQube's quality gate. Prints one line per
# component (OK / ERROR + dashboard link); exits 1 if any gate failed.
#
# Server: SONAR_HOST_URL (default http://localhost:9000, scripts/support-services.sh).
# Token:  SONAR_TOKEN, else ~/.config/banking-e2e/sonar-token. Passed through
#         the environment, never on the command line.
set -uo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
HOST="${SONAR_HOST_URL:-http://localhost:9000}"
PLUGIN=org.sonarsource.scanner.maven:sonar-maven-plugin:5.9.0.7382:sonar
export SONAR_TOKEN="${SONAR_TOKEN:-$(cat ~/.config/banking-e2e/sonar-token 2>/dev/null)}"
[ -n "$SONAR_TOKEN" ] || { echo "No Sonar token (SONAR_TOKEN or ~/.config/banking-e2e/sonar-token)" >&2; exit 2; }
[ "$#" -gt 0 ] || { echo "Usage: $0 <component>..." >&2; exit 2; }
curl -sf -m 10 "$HOST/api/system/status" | grep -q '"UP"' \
  || { echo "SonarQube at $HOST is not up (./scripts/support-services.sh)" >&2; exit 2; }

cd "$REPO_DIR"
results=(); failed=0
for c in "$@"; do
  key="banking-$c"
  echo ""
  echo "=> SonarQube: $c  (project $key)"
  common=(-Dsonar.host.url="$HOST" -Dsonar.projectKey="$key" -Dsonar.projectName="banking $c"
          -Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=300)
  if [ "$c" = react-frontend ]; then
    [ -f react-frontend/coverage/lcov.info ] \
      || echo "WARNING: no react-frontend/coverage/lcov.info (run npm run test:coverage): coverage will be 0%"
    tests='src/**/*.test.js,src/**/*.test.jsx,src/test/**'
    ( cd react-frontend && sonar-scanner "${common[@]}" -Dsonar.sources=src \
        -Dsonar.exclusions="**/node_modules/**,**/dist/**,$tests" \
        -Dsonar.tests=src -Dsonar.test.inclusions="$tests" \
        -Dsonar.javascript.lcov.reportPaths=coverage/lcov.info )
    rc=$?
  else
    JAVA_HOME="$(/usr/libexec/java_home -v 17)" ./mvnw -B -ntp -q -f "$c/pom.xml" "$PLUGIN" "${common[@]}"
    rc=$?
  fi
  status=$(curl -s -m 10 -u "$SONAR_TOKEN:" "$HOST/api/qualitygates/project_status?projectKey=$key" \
           | jq -r '.projectStatus.status // "UNKNOWN"')
  [ "$rc" = 0 ] && [ "$status" = OK ] || failed=1
  results+=("$(printf '%-22s %-7s %s' "$c" "$status" "$HOST/dashboard?id=$key")")
done

echo ""
echo "Quality gate (Sonar way):"
printf '  %s\n' "${results[@]}"
exit "$failed"
