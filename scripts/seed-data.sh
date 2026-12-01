#!/usr/bin/env bash
# Sample data for every page of the website, created through the real APIs
# (so ownership and admin rules apply exactly as for a user):
#
#   bank admin (bankadmin):  countries, bank customer records, employees
#   5 demo customers:        accounts with opening deposits, transfers
#                            between each other, scheduled bill payments
#                            (→ transactions and notifications)
#
#   ./scripts/seed-data.sh [sit|oat]     (default sit)
#
# Safe to re-run: existing countries, customers, employees and users are kept;
# a demo user who already has accounts gets no new accounts or activity.
# Demo users log in with password DEMO_PASSWORD (default Demo@12345).
set -uo pipefail

ENV="${1:-sit}"
SITE="https://$ENV.banking.localhost"
SECRETS="$HOME/.config/banking-e2e"
DEMO_PASSWORD="${DEMO_PASSWORD:-Demo@12345}"
CURL=(curl -s -m 20 --cacert "$SECRETS/ca.crt")
JSON='Content-Type: application/json'

post() {  # post <token> <path> <json> → "HTTP body"
  "${CURL[@]}" -w '\n%{http_code}' -X POST "$SITE$2" -H "$JSON" ${1:+-H "Authorization: Bearer $1"} -d "$3"
}
ok() { local code; code=$(tail -1 <<<"$1"); [[ "$code" =~ ^20 ]]; }
login() { "${CURL[@]}" -X POST "$SITE/api/v1/auth/login" -H "$JSON" -d "{\"username\":\"$1\",\"password\":\"$2\"}" | jq -r '.token // empty'; }

ADMIN_PW="$(cat "$SECRETS/admin-$ENV" 2>/dev/null)"
ADMIN=$(login bankadmin "$ADMIN_PW")
[ -n "$ADMIN" ] || { echo "Can't log in as bankadmin on $SITE (password: $SECRETS/admin-$ENV)" >&2; exit 1; }
echo "Seeding $SITE"

# ── Bank admin: master data, customer records, employees ────────────────────
n=0; for c in "India:IN" "Singapore:SG" "United Arab Emirates:AE" "United Kingdom:GB" "United States:US"; do
  ok "$(post "$ADMIN" /api/common/countries "{\"name\":\"${c%%:*}\",\"code\":\"${c##*:}\"}")" && n=$((n+1))
done; echo "  countries:        $n new"

n=0; while IFS='|' read -r first last email phone city; do
  ok "$(post "$ADMIN" /api/v1/customers "{\"firstName\":\"$first\",\"lastName\":\"$last\",\"email\":\"$email\",\"phone\":\"$phone\",\"city\":\"$city\"}")" && n=$((n+1))
done <<'DATA'
Ravi|Kumar|ravi.kumar@example.com|+91 98400 11201|Chennai
Priya|Sharma|priya.sharma@example.com|+91 98100 22302|New Delhi
Arjun|Mehta|arjun.mehta@example.com|+91 98200 33403|Mumbai
Ananya|Iyer|ananya.iyer@example.com|+91 98450 44504|Bengaluru
Vikram|Singh|vikram.singh@example.com|+91 98880 55605|Chandigarh
Meera|Nair|meera.nair@example.com|+91 94470 66706|Kochi
Karthik|Rao|karthik.rao@example.com|+91 99490 77807|Hyderabad
Sneha|Patel|sneha.patel@example.com|+91 98250 88908|Ahmedabad
Rahul|Verma|rahul.verma@example.com|+91 98390 99009|Lucknow
Divya|Menon|divya.menon@example.com|+91 98950 10110|Thiruvananthapuram
Aditya|Joshi|aditya.joshi@example.com|+91 98220 21211|Pune
Fatima|Sheikh|fatima.sheikh@example.com|+91 98310 32312|Kolkata
DATA
echo "  bank customers:   $n new"

n=0; while IFS='|' read -r first last email dept salary phone; do
  ok "$(post "$ADMIN" /api/v1/employees "{\"firstName\":\"$first\",\"lastName\":\"$last\",\"email\":\"$email\",\"department\":\"$dept\",\"salary\":$salary,\"phone\":\"$phone\"}")" && n=$((n+1))
done <<'DATA'
Suresh|Krishnan|suresh.krishnan@cloudbank.example|Retail Banking|145000|+91 44 4000 1001
Lakshmi|Subramanian|lakshmi.s@cloudbank.example|Risk Management|168000|+91 44 4000 1002
Imran|Khan|imran.khan@cloudbank.example|Operations|92000|+91 44 4000 1003
Neha|Gupta|neha.gupta@cloudbank.example|Information Technology|155000|+91 44 4000 1004
Rohan|Das|rohan.das@cloudbank.example|Treasury|172000|+91 44 4000 1005
Kavya|Reddy|kavya.reddy@cloudbank.example|Compliance|128000|+91 44 4000 1006
Manoj|Pillai|manoj.pillai@cloudbank.example|Customer Support|68000|+91 44 4000 1007
Pooja|Bhat|pooja.bhat@cloudbank.example|Loans|118000|+91 44 4000 1008
DATA
echo "  employees:        $n new"

# ── Demo customers: accounts, transfers, bill payments ──────────────────────
declare -A TOKEN SAV NUM FRESH
#        user          savings  second-account
USERS=("ravi.kumar:250000:SALARY:85000" "priya.sharma:180000:CURRENT:60000" "arjun.mehta:420000:CURRENT:150000"
       "ananya.iyer:95000:SALARY:72000" "vikram.singh:310000:CURRENT:40000")
for spec in "${USERS[@]}"; do
  IFS=: read -r u dep type2 dep2 <<<"$spec"
  t=$(login "$u" "$DEMO_PASSWORD")
  if [ -z "$t" ]; then
    post "" /api/v1/auth/register "{\"username\":\"$u\",\"email\":\"$u@example.com\",\"password\":\"$DEMO_PASSWORD\"}" >/dev/null
    t=$(login "$u" "$DEMO_PASSWORD")
  fi
  [ -n "$t" ] || { echo "  $u: can't log in (exists with another password?), skipped"; continue; }
  TOKEN[$u]=$t
  accts=$("${CURL[@]}" "$SITE/api/v1/accounts" -H "Authorization: Bearer $t")
  if [ "$(jq length <<<"$accts")" -gt 0 ]; then
    FRESH[$u]=0
  else
    post "$t" /api/v1/accounts "{\"accountType\":\"SAVINGS\",\"initialDeposit\":$dep}" >/dev/null
    post "$t" /api/v1/accounts "{\"accountType\":\"$type2\",\"initialDeposit\":$dep2}" >/dev/null
    accts=$("${CURL[@]}" "$SITE/api/v1/accounts" -H "Authorization: Bearer $t"); FRESH[$u]=1
  fi
  SAV[$u]=$(jq -r '[.[] | select(.accountType=="SAVINGS")][0].id // .[0].id' <<<"$accts")
  NUM[$u]=$(jq -r '[.[] | select(.accountType=="SAVINGS")][0].accountNumber // .[0].accountNumber' <<<"$accts")
  printf '  %-14s %s  savings %s%s\n' "$u" "$(jq -r 'map("\(.accountType) \(.balance)") | join(", ")' <<<"$accts")" "${NUM[$u]}" \
    "$([ "${FRESH[$u]}" = 1 ] && echo "  (new)")"
done

transfers=0
while IFS='|' read -r from to amount note; do
  [ "${FRESH[$from]:-0}" = 1 ] && [ -n "${NUM[$to]:-}" ] || continue
  ok "$(post "${TOKEN[$from]}" /api/v1/accounts/transfer "{\"fromAccountId\":${SAV[$from]},\"toAccountNumber\":\"${NUM[$to]}\",\"amount\":$amount,\"description\":\"$note\"}")" \
    && transfers=$((transfers+1))
done <<'DATA'
ravi.kumar|priya.sharma|12500|Rent share December
priya.sharma|ananya.iyer|2400|Dinner split
arjun.mehta|vikram.singh|50000|Loan repayment
ananya.iyer|ravi.kumar|1800|Movie tickets
vikram.singh|arjun.mehta|7500|Cricket kit
ravi.kumar|arjun.mehta|3200|Birthday gift
arjun.mehta|priya.sharma|15000|Freelance design work
priya.sharma|vikram.singh|999|Book club
ananya.iyer|vikram.singh|4500|Trip advance
vikram.singh|ravi.kumar|2100|Groceries
DATA
echo "  transfers:        $transfers"

payments=0
for u in "${!TOKEN[@]}"; do
  [ "${FRESH[$u]}" = 1 ] || continue
  for amt in 1450 649 1199; do
    ok "$(post "${TOKEN[$u]}" /api/v1/payments "{\"accountId\":${SAV[$u]},\"amount\":$amt,\"status\":\"SCHEDULED\"}")" && payments=$((payments+1))
  done
done
echo "  bill payments:    $payments"
echo ""
echo "Demo logins on $SITE: ravi.kumar, priya.sharma, arjun.mehta, ananya.iyer, vikram.singh  (password $DEMO_PASSWORD)"
echo "Bank admin: bankadmin  (password: cat $SECRETS/admin-$ENV)"
