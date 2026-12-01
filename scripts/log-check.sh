#!/bin/bash
# End-to-end check of central logging for one environment:
#   1. a real transfer through the website's HTTPS entry point
#        browser path → ingress → frontend nginx → api-gateway → account-service
#        → (Feign) transaction-service → (Kafka) notification-service
#      and its trace id from the X-Trace-Id response header;
#   2. Elasticsearch (ELK, scripts/elk.sh) must hold log lines with that
#      trace_id from every one of those services (proves collection through
#      Filebeat → Logstash → Elasticsearch and trace propagation end to end);
#   3. every Deployment in the namespace must have shipped logs recently;
#   4. ERROR lines per service in the window are reported (not a failure).
#
#   ./scripts/log-check.sh [sit|oat]      (default sit; exits 1 on a failed check)
#
# Uses two dedicated users (logcheck.alpha / logcheck.beta, password in
# ~/.config/banking-e2e/logcheck-<env>); each run moves ₹1 between them.
set -uo pipefail

ENV="${1:-sit}"
WINDOW="${WINDOW:-15m}"
SECRETS="$HOME/.config/banking-e2e"
SITE="https://$ENV.banking.localhost"
CURL=(curl -s -m 20 --cacert "$SECRETS/ca.crt")
JSON='Content-Type: application/json'
HOPS=(api-gateway account-service transaction-service notification-service)
QUIET=(mysql postgres kafka)   # infrastructure that may legitimately be silent

kubectl get elasticsearch logs -n logging >/dev/null 2>&1 || { echo "No central logging (ELK in namespace logging): run ./scripts/elk.sh" >&2; exit 2; }
kubectl get ns "$ENV" >/dev/null 2>&1 || { echo "Environment $ENV is not deployed" >&2; exit 2; }

PORT=$((31000 + RANDOM % 1000))
kubectl -n logging port-forward svc/logs-es-http "$PORT:9200" >/dev/null 2>&1 & PF=$!
trap 'kill $PF 2>/dev/null' EXIT
ES_PW="$(kubectl -n logging get secret logs-es-elastic-user -o jsonpath='{.data.elastic}' | base64 -d)"
ES() {  # ES <json query> → search response over the banking log indices
  curl -sk -u "elastic:$ES_PW" -H 'Content-Type: application/json' "https://127.0.0.1:$PORT/logstash-banking-*/_search" -d "$1"
}
for _ in $(seq 1 20); do curl -sfk -u "elastic:$ES_PW" "https://127.0.0.1:$PORT/" >/dev/null && break; sleep 1; done

# ── 1. A traced transfer ────────────────────────────────────────────────────
PW_FILE="$SECRETS/logcheck-$ENV"
[ -s "$PW_FILE" ] || ( umask 077; openssl rand -base64 24 | tr -d '/+=' | cut -c1-16 > "$PW_FILE" )
PW="$(cat "$PW_FILE")"
login() {  # login <user> → JSON with token (registers the user first if needed)
  local r; r=$("${CURL[@]}" -X POST "$SITE/api/v1/auth/login" -H "$JSON" -d "{\"username\":\"$1\",\"password\":\"$PW\"}")
  if ! jq -e .token >/dev/null 2>&1 <<<"$r"; then
    "${CURL[@]}" -o /dev/null -X POST "$SITE/api/v1/auth/register" -H "$JSON" \
      -d "{\"username\":\"$1\",\"email\":\"$1@logcheck.example\",\"password\":\"$PW\"}"
    r=$("${CURL[@]}" -X POST "$SITE/api/v1/auth/login" -H "$JSON" -d "{\"username\":\"$1\",\"password\":\"$PW\"}")
  fi
  echo "$r"
}
account() {  # account <token> <deposit> → the user's first account (opened if none)
  local a; a=$("${CURL[@]}" "$SITE/api/v1/accounts" -H "Authorization: Bearer $1" | jq -c '.[0] // empty')
  [ -n "$a" ] || a=$("${CURL[@]}" -X POST "$SITE/api/v1/accounts" -H "$JSON" -H "Authorization: Bearer $1" \
                        -d "{\"accountType\":\"SAVINGS\",\"initialDeposit\":$2}")
  echo "$a"
}
TA=$(login logcheck.alpha | jq -r '.token // empty'); TB=$(login logcheck.beta | jq -r '.token // empty')
[ -n "$TA" ] && [ -n "$TB" ] || { echo "FAIL: could not log in through $SITE"; exit 1; }
FROM=$(account "$TA" 1000000 | jq -r .id); TO=$(account "$TB" 0 | jq -r .accountNumber)

HDRS=$(mktemp); trap 'kill $PF 2>/dev/null; rm -f "$HDRS"' EXIT
code=$("${CURL[@]}" -o /dev/null -D "$HDRS" -w '%{http_code}' -X POST "$SITE/api/v1/accounts/transfer" -H "$JSON" \
        -H "Authorization: Bearer $TA" -d "{\"fromAccountId\":$FROM,\"toAccountNumber\":\"$TO\",\"amount\":1,\"description\":\"log check\"}")
TRACE=$(tr -d '\r' < "$HDRS" | awk -F': ' 'tolower($1)=="x-trace-id" {print $2}')
echo "Transfer through $SITE → HTTP $code, trace $TRACE"
[ "$code" = 200 ] && [ -n "$TRACE" ] || { echo "FAIL: transfer failed or no X-Trace-Id header"; exit 1; }

# ── 2. The trace in every hop ───────────────────────────────────────────────
failed=0
by_service() {  # buckets "service count" for trace $TRACE
  ES "{\"size\":0,\"query\":{\"term\":{\"trace_id\":\"$TRACE\"}},\"aggs\":{\"s\":{\"terms\":{\"field\":\"service\",\"size\":50}}}}" \
    | jq -r '.aggregations.s.buckets[]? | "\(.key) \(.doc_count)"'
}
echo ""
echo "trace_id $TRACE in Elasticsearch:"
for _ in $(seq 1 40); do   # Filebeat → Logstash → Elasticsearch takes a few seconds
  seen=$(by_service)
  missing=0; for h in "${HOPS[@]}"; do grep -q "^$h " <<<"$seen" || missing=1; done
  [ "$missing" = 0 ] && break; sleep 3
done
for h in "${HOPS[@]}"; do
  n=$(awk -v s="$h" '$1==s {print $2}' <<<"$seen")
  if [ -n "$n" ]; then printf '  %-22s %3s lines  OK\n' "$h" "$n"; else printf '  %-22s   0 lines  MISSING\n' "$h"; failed=1; fi
done
ES "{\"size\":50,\"query\":{\"term\":{\"trace_id\":\"$TRACE\"}},\"sort\":[{\"@timestamp\":\"asc\"}],\"_source\":[\"service\",\"message\"]}" \
  | jq -r '.hits.hits[]._source | "    \(.service): \(.message)"' | cut -c1-150

# ── 3. Every Deployment ships logs ──────────────────────────────────────────
echo ""
echo "Log lines per service in the last $WINDOW (namespace $ENV):"
agg() {  # agg <extra filter json or empty> → "service count"
  ES "{\"size\":0,\"query\":{\"bool\":{\"filter\":[{\"term\":{\"env\":\"$ENV\"}},{\"range\":{\"@timestamp\":{\"gte\":\"now-$WINDOW\"}}}$1]}},\"aggs\":{\"s\":{\"terms\":{\"field\":\"service\",\"size\":100}}}}" \
    | jq -r '.aggregations.s.buckets[]? | "\(.key) \(.doc_count)"'
}
counts=$(agg ""); errors=$(agg ',{"term":{"log_level":"ERROR"}}')
for app in $(kubectl get deploy -n "$ENV" -o jsonpath='{range .items[*]}{.spec.template.metadata.labels.app}{" "}{.spec.template.metadata.labels.app\.kubernetes\.io/name}{"\n"}{end}' | awk '{print $1 ? $1 : $2}' | sort -u); do
  n=$(awk -v a="$app" '$1==a {print $2}' <<<"$counts"); e=$(awk -v a="$app" '$1==a {print $2}' <<<"$errors")
  if [ -n "$n" ]; then status=OK
  elif printf '%s\n' "${QUIET[@]}" | grep -qx "$app"; then status="quiet (ok for infrastructure)"
  else status="NO LOGS"; failed=1; fi
  printf '  %-26s %6s lines  %3s errors  %s\n' "$app" "${n:-0}" "${e:-0}" "$status"
done

echo ""
[ "$failed" = 0 ] && echo "LOG CHECK PASSED" || echo "LOG CHECK FAILED"
echo "Kibana: https://kibana.banking.localhost/app/discover#/view/banking-logs-search?_a=(query:(language:kuery,query:'trace_id:\"$TRACE\"'))&_g=(time:(from:now-1h,to:now))"
exit $failed
