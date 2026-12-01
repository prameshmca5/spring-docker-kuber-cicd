#!/bin/bash
# Set up (or repair) the local Jenkins that runs the CI/CD pipeline (Jenkinsfile).
#
#   http://localhost:9090   SIT level: banking-backend, banking-frontend, banking-infra
#                           OAT level: banking-oat   (log in with your Jenkins user)
#
# - Jenkins LTS from Homebrew, run as a launchd agent (local.jenkins) on
#   127.0.0.1:9090 with JENKINS_HOME=~/.jenkins, so existing users, jobs and
#   build history are kept. Starts at login and restarts if it stops.
# - Backs up the Jenkins config (not build history) once, before first use.
# - Installs the plugins in jenkins/plugins.txt and updates every installed
#   plugin to the latest version that fits this Jenkins (like "Update all" in
#   the UI). Updating only the new ones isn't enough after a Jenkins upgrade:
#   they need newer versions of plugins that are already there.
# - Creates the three jobs from jenkins/job.xml.tmpl if missing, each reacting
#   only to its own folders, and disables the old all-in-one job banking-cicd
#   (its history stays). Creates the manual OAT job banking-oat
#   (jenkins/oat-job.xml). 4 executors, so the jobs can run side by side.
#
# Safe to re-run. Stop:  launchctl bootout gui/$(id -u)/local.jenkins
set -euo pipefail

REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JENKINS_HOME="${JENKINS_HOME:-$HOME/.jenkins}"
PORT=9090
LABEL=local.jenkins
PLIST="$HOME/Library/LaunchAgents/$LABEL.plist"
BREW="$(brew --prefix)"
WAR="$BREW/opt/jenkins-lts/libexec/jenkins.war"
JAVA="$BREW/opt/openjdk@21/bin/java"
PM_VERSION=2.16.0
PM_JAR="$HOME/.cache/jenkins-plugin-manager/jenkins-plugin-manager-$PM_VERSION.jar"

[ -f "$WAR" ] || { echo "=> Installing Jenkins LTS"; brew install jenkins-lts; }
mkdir -p "$JENKINS_HOME/plugins" "$JENKINS_HOME/logs"

echo "=> Stopping Jenkins (if running)"
launchctl bootout "gui/$(id -u)/$LABEL" 2>/dev/null || true
for _ in $(seq 1 30); do
  curl -s -o /dev/null -m 2 "http://127.0.0.1:$PORT/login" || break; sleep 1
done

BACKUP="$HOME/.jenkins-config-backup.tgz"
if [ ! -f "$BACKUP" ]; then
  echo "=> Backing up Jenkins config (without build history) to $BACKUP"
  tar -czf "$BACKUP" -C "$(dirname "$JENKINS_HOME")" \
    --exclude '*/builds' --exclude '*/workspace' --exclude '*/caches' --exclude '*/war' \
    "$(basename "$JENKINS_HOME")"
fi

echo "=> Plugins (jenkins/plugins.txt)"
if [ ! -f "$PM_JAR" ]; then
  mkdir -p "$(dirname "$PM_JAR")"
  base="https://github.com/jenkinsci/plugin-installation-manager-tool/releases/download/$PM_VERSION"
  curl -fsSL -o "$PM_JAR" "$base/jenkins-plugin-manager-$PM_VERSION.jar"
  expected="$(curl -fsSL "$base/jenkins-plugin-manager-$PM_VERSION.jar.sha256" | awk '{print $1}')"
  actual="$(shasum -a 256 "$PM_JAR" | awk '{print $1}')"
  [ "$expected" = "$actual" ] || { rm -f "$PM_JAR"; echo "plugin manager checksum mismatch" >&2; exit 1; }
fi
wanted="$(sed 's/#.*//' "$REPO_DIR/jenkins/plugins.txt" | xargs)"
installed="$(find "$JENKINS_HOME/plugins" -maxdepth 1 \( -name '*.jpi' -o -name '*.hpi' \) -exec basename {} \; \
  | sed -E 's/\.(jpi|hpi)$//' | xargs)"
# shellcheck disable=SC2086
"$JAVA" -jar "$PM_JAR" --war "$WAR" --plugin-download-directory "$JENKINS_HOME/plugins" \
  --plugins $wanted $installed 2>&1 | tail -20

# Folders (Java regexes, one per line) whose changes start each job.
BACKEND_MODULES='(discovery-server|api-gateway|account-service|customer-service|transaction-service|notification-service|payment-service|common-service|employee-service|auth-service)'
regions_backend="$BACKEND_MODULES/.*
helm-charts/(banking-service|springbootapp-auth)/.*
pom\\.xml
mvnw
\\.mvn/.*
banking-platform/.*"
regions_frontend='react-frontend/.*
helm-charts/springbootapp-frontend/.*'
regions_infra='helm-charts/env-infra/.*'

# Created if missing, rewritten when the template or regions changed (build
# history is kept: it lives in builds/, not in config.xml).
for group in backend frontend infra; do
  dir="$JENKINS_HOME/jobs/banking-$group"
  mkdir -p "$dir"
  regions_var="regions_$group"
  GROUP="$group" REGIONS="${!regions_var}" python3 - "$REPO_DIR/jenkins/job.xml.tmpl" > "$dir/config.xml.new" <<'PY'
import os, sys
from xml.sax.saxutils import escape
t = open(sys.argv[1]).read()
sys.stdout.write(t.replace('@GROUP@', os.environ['GROUP']).replace('@REGIONS@', escape(os.environ['REGIONS'])))
PY
  if [ ! -f "$dir/config.xml" ]; then echo "=> Creating job banking-$group"; mv "$dir/config.xml.new" "$dir/config.xml"
  elif ! cmp -s "$dir/config.xml.new" "$dir/config.xml"; then echo "=> Updating job banking-$group"; mv "$dir/config.xml.new" "$dir/config.xml"
  else rm -f "$dir/config.xml.new"; fi
done

# OAT level: one manual job that promotes what SIT runs (jenkins/oat-job.xml).
if [ ! -f "$JENKINS_HOME/jobs/banking-oat/config.xml" ]; then
  echo "=> Creating job banking-oat"
  mkdir -p "$JENKINS_HOME/jobs/banking-oat"
  cp "$REPO_DIR/jenkins/oat-job.xml" "$JENKINS_HOME/jobs/banking-oat/config.xml"
fi

# Daily certificate check (jenkins/cert-check-job.xml, Jenkinsfile.certs).
if [ ! -f "$JENKINS_HOME/jobs/banking-cert-check/config.xml" ]; then
  echo "=> Creating job banking-cert-check"
  mkdir -p "$JENKINS_HOME/jobs/banking-cert-check"
  cp "$REPO_DIR/jenkins/cert-check-job.xml" "$JENKINS_HOME/jobs/banking-cert-check/config.xml"
fi

old="$JENKINS_HOME/jobs/banking-cicd/config.xml"
if [ -f "$old" ] && grep -q '<disabled>false</disabled>' "$old"; then
  echo "=> Disabling the old job banking-cicd (history kept)"
  sed -i '' 's|<disabled>false</disabled>|<disabled>true</disabled>|' "$old"
fi
sed -i '' -E 's|<numExecutors>[0-9]+</numExecutors>|<numExecutors>4</numExecutors>|' "$JENKINS_HOME/config.xml"

# Polling compares GitHub with the commit the last build checked out, so it
# does nothing until one build has checked out (e.g. if the first build ran
# before the Jenkinsfile was pushed). At startup, start a build when there is
# no such baseline. Runs inside Jenkins' own startup (init.groovy.d), so no
# login or API token is needed. Does nothing once a build has checked out.
mkdir -p "$JENKINS_HOME/init.groovy.d"
rm -f "$JENKINS_HOME/init.groovy.d/banking-cicd-first-build.groovy"
cat > "$JENKINS_HOME/init.groovy.d/banking-first-builds.groovy" <<'EOF'
// Written by scripts/jenkins.sh: give SCM polling a baseline for each job.
// A first build deploys all of that job's components (to SIT, then OAT after
// approval); later builds deploy only what changed.
['banking-backend', 'banking-frontend', 'banking-infra', 'banking-cert-check'].each { name ->
  def job = jenkins.model.Jenkins.get().getItemByFullName(name)
  def last = job?.getLastBuild()
  if (job != null && (last == null || (!last.isBuilding() && last.getSCMs().isEmpty()))) {
    job.scheduleBuild2(0)
    println "${name}: no checked-out build yet, scheduled one"
  }
}
EOF

echo "=> launchd agent $LABEL"
cat > "$PLIST" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>Label</key><string>$LABEL</string>
  <key>ProgramArguments</key>
  <array>
    <string>$JAVA</string>
    <string>-Xmx2g</string>
    <string>-Djava.awt.headless=true</string>
    <string>-jar</string>
    <string>$WAR</string>
    <string>--httpListenAddress=127.0.0.1</string>
    <string>--httpPort=$PORT</string>
  </array>
  <key>EnvironmentVariables</key>
  <dict>
    <key>JENKINS_HOME</key><string>$JENKINS_HOME</string>
    <key>PATH</key><string>$BREW/bin:/usr/local/bin:/usr/bin:/bin:/usr/sbin:/sbin</string>
    <key>LANG</key><string>en_US.UTF-8</string>
  </dict>
  <key>RunAtLoad</key><true/>
  <key>KeepAlive</key><true/>
  <key>StandardOutPath</key><string>$JENKINS_HOME/logs/launchd.log</string>
  <key>StandardErrorPath</key><string>$JENKINS_HOME/logs/launchd.log</string>
</dict>
</plist>
EOF
: > "$JENKINS_HOME/logs/launchd.log"
launchctl bootstrap "gui/$(id -u)" "$PLIST"

echo "=> Waiting for Jenkins on http://localhost:$PORT"
for _ in $(seq 1 120); do
  code=$(curl -s -o /dev/null -m 3 -w '%{http_code}' "http://127.0.0.1:$PORT/login" || true)
  [ "$code" = 200 ] && break; sleep 2
done
echo "   /login → HTTP $code"
grep -E 'Jenkins is fully up|SEVERE' "$JENKINS_HOME/logs/launchd.log" | tail -5 || true
echo "Ready.  http://localhost:$PORT/   SIT: banking-backend, banking-frontend, banking-infra   OAT: banking-oat   Certificates: banking-cert-check"
