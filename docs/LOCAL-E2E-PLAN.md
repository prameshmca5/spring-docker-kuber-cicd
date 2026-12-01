# Local end-to-end pipeline plan

A scaled-down copy of the work pipeline (Azure DevOps → SKE) that runs free on this MacBook:
**GitHub Actions on a self-hosted runner → local registry → minikube (`sit`, `oat`), deployed by Helm through Ansible.**

The runner must live on the Mac: GitHub's cloud runners cannot reach a cluster on a laptop.

## Tool mapping

| Work (Azure DevOps)          | Local version                                              |
|------------------------------|------------------------------------------------------------|
| Azure Pipelines + sc-linux   | GitHub Actions + self-hosted runner (macOS, arm64)         |
| Maven build                  | `./mvnw verify`                                            |
| GitLeaks                     | `gitleaks`                                                 |
| SonarQube                    | SonarQube Community in Docker (`:9000`)                    |
| Nexus dependency scan        | `trivy fs` (fast) or OWASP Dependency-Check (thorough)     |
| Checkov                      | `checkov` on `helm-charts/` and Dockerfiles                |
| Aqua image scan              | `trivy image`                                              |
| JFrog (images + Helm)        | minikube `registry` addon (OCI images **and** Helm charts) |
| Vault                        | Vault dev mode in Docker (`:8200`)                         |
| Cosign signing               | `cosign` with a local key pair                             |
| SKE + SIT/OAT stages         | minikube with `sit` and `oat` namespaces                   |
| Deploy                       | Helm chart driven by Ansible (`kubernetes.core.helm`)      |
| Stage approvals              | GitHub Environments with required reviewers                |

## Where things stand (checked 2026-11-30)

- **Installed:** docker, minikube, kubectl, helm, ansible, trivy, gitleaks, cosign, checkov, gh, mvn, java.
  **Not installed:** the `vault` CLI. It's optional, because Vault itself runs in Docker.
- **Cluster:** minikube (docker driver, k8s v1.35.1) is running. The `sit` and `oat` namespaces already exist. metrics-server is enabled and ingress is not.

### Problems in the repo that the phases below fix

1. Charts use `pullPolicy: Never` with `:latest` tags. Cosign can't sign a tag that isn't in a registry, and `latest` breaks rollbacks. Move to `<registry>/<image>:<git-sha>`. *(Fixed for the banking-service, auth and frontend charts.)*
2. `auth-service` is in `pom.xml` and has its own chart (`helm-charts/springbootapp-auth`), but no script built its image or installed the chart. *(Fixed: it's now built and loaded, and `install-backend.sh` installs it as release `springbootapp-auth`, which is the service name the gateway routes to.)*
3. `deploy-all.sh` calls `$HELM`, which is never defined. *(Fixed.)*
4. Environment values exist only for `dev` (all services) and `sit`/`prod` (account-service only). There is no `oat` folder.
5. `Jenkinsfile` has an empty `tools {}` block, which is invalid. Delete it once Actions replaces Jenkins. *(Fixed: the Jenkins setup has been removed.)*
6. `.github/workflows/main.yml` triggers on `main`, but the default branch is `master`. `docker-image.yml` builds a throwaway tag. Replace both. *(Fixed: both removed.)*
7. Built jars are committed (`transaction-service-0.0.1-SNAPSHOT.jar` is 98 MB, plus `micro.jar`). Remove them and add `*.jar` to `.gitignore`, otherwise every gitleaks/trivy run scans them. *(Fixed.)*
8. Scripts hardcode `/opt/homebrew/bin/...`. That's fine on this Mac, but use `command -v` instead.

## Quick reference

| What | Where |
|---|---|
| Website | https://sit.banking.localhost, https://oat.banking.localhost (register, then log in; http redirects to https) |
| Pipelines, test results | http://localhost:9090 → SIT: `banking-backend`, `banking-frontend`, `banking-infra`; OAT: `banking-oat`; daily `banking-cert-check` (log in with your Jenkins user) |
| Certificates | `./scripts/cert-check.sh` (validity, days left), `kubectl get certificate -A` |
| Central logs (ELK) | https://kibana.banking.localhost (login `admin` / `admin`, or `elastic` with `~/.config/banking-e2e/elastic-password`) → Discover → "Banking logs" |
| Website with `npm run dev` | `./scripts/dev-connect.sh sit`, then `cd react-frontend && npm run dev` → http://localhost:5173 (API: SIT's gateway) |
| A service from your IDE | `./scripts/dev-connect.sh sit account-service`, then run "Local: account-service" **and** "Local: api-gateway" in VS Code |
| Sample data | `./scripts/seed-data.sh sit` (demo logins `ravi.kumar`, `priya.sharma`, `arjun.mehta`, `ananya.iyer`, `vikram.singh` / `Demo@12345`) |
| SonarQube / Vault | http://localhost:9000 / http://localhost:8200/ui (token `root`) |
| Cluster | `k9s -n sit`, `minikube dashboard`, `kubectl get pods -n sit` |

`*.localhost` names resolve to the Mac itself (no `/etc/hosts` entries). The `ingress-forward` container passes the Mac's ports 80 and 443 to the
minikube ingress controller, which picks the environment's frontend by host name. The frontend's nginx serves the React app and proxies
`/api/` to that environment's api-gateway.

**Namespaces and the API entry point:** the website runs in its own namespace, `<env>-web` (`sit-web`, `oat-web`); the backend
(gateway, services, databases, Kafka) in `<env>`. One host, two Ingresses merged by the controller: `https://<env>.banking.localhost/`
→ the website's nginx in `<env>-web` (static files only, no proxy), and `/api/` → the api-gateway in `<env>` (Ingress `api`). Each
namespace has its own `banking-tls` certificate for the host. The deploy moves an existing website release from `<env>` to `<env>-web`
on its first run (old release removed first: the controller refuses two Ingresses for the same host and path). Ingress class:
`ingress_class` in `group_vars/all.yml`.

**Local development against SIT:** `./scripts/dev-connect.sh sit` (leave it running) forwards SIT's MySQL to `localhost:13306`,
Postgres to `localhost:15432`, Kafka to `localhost:9092` and every service to `localhost:180xx`, and writes git-ignored
`.env.local/<service>.env` with the database URL and credentials from Vault. VS Code's launch configurations ("Local: <service> (SIT
data)", `.vscode/launch.json`) start a service with Spring profile `local` (`dev/application-local.yml`): no Eureka registration, Feign
calls to the forwarded SIT services, plain-text logs. IntelliJ: use the env file (EnvFile plugin) and the same program argument
`--spring.config.additional-location=optional:file:dev/`. Database view in the IDE: the MySQL/Postgres details the script prints. Kafka
from the Mac needs `127.0.0.1 kafka.sit.svc.cluster.local` in `/etc/hosts` (the script prints the line). Changes you make locally are real
SIT data. Call a local service as a signed-in user with the gateway's header, e.g. `curl -H 'X-User-Id: 42' localhost:8081/api/v1/accounts`.
**Mixing local and SIT** (`./scripts/dev-connect.sh sit <service>...`): name the services you'll run in the IDE; everything else stays
in SIT. The script then writes `<SERVICE>_URL=http://localhost:<port>` into every env file (the gateway's routes and Feign calls follow
those, defaults in `dev/application-local.yml` point at the SIT forwards), adds api-gateway to the local list (the website's calls must
pass a gateway that knows your service) and points `npm run dev` at it (`react-frontend/.env.development.local`, `API_TARGET`):

| Command | Run in the IDE | `npm run dev` calls |
|---|---|---|
| `dev-connect.sh sit` | nothing | SIT's gateway (`localhost:18080`) → SIT services |
| `dev-connect.sh sit account-service` | account-service, api-gateway | local gateway (`localhost:8080`) → local account-service, SIT for the rest |
| `dev-connect.sh sit account-service payment-service` | both + api-gateway | local gateway → the two local services, SIT for the rest |

Restart `npm run dev` after changing the list. "http proxy error … ECONNREFUSED" from Vite means nothing listens where `API_TARGET`
points: start dev-connect (and the local api-gateway when you named services).

**Architecture:** business services share the library **`banking-platform`** (root module, auto-configured): one error body
(`ApiError`: status, message, details, path, traceId), `Caller` (the gateway's `X-User-Id` / `X-User-Role`) as a controller parameter,
admin-only paths by configuration (`platform.security.admin-paths` / `admin-write-paths`), the **transactional outbox**
(`platform.outbox.enabled`: Kafka events are stored in the same commit as the change and relayed afterwards, carrying the request's
`traceparent`), **Idempotency-Key** support (`platform.idempotency.enabled`: a repeated request returns the stored first response), and
Resilience4j defaults for Feign (circuit breaker, time limits; 404/409/422 don't count as failures). Services are layered `api`
(controllers, DTOs) → `application` (use cases) → `domain` (model and rules, no Spring logic) → `infrastructure` (JPA, Kafka, Feign);
employee-service keeps its older controller/service/repository layering. A change under `banking-platform/` rebuilds every service.

**Banking logic:**
- **Double-entry ledger** (transaction-service): account-service publishes a balanced journal for every money movement (topic
  `ledger.postings`, through the outbox); the ledger rejects unbalanced journals and posts each journal id once. Customer accounts are
  liabilities (DEBIT lowers, CREDIT raises); external sides are `EXTERNAL:CASH` (deposits) and `EXTERNAL:BILLERS` (bill payments). The
  Transactions page reads the ledger; pre-ledger history was migrated once against `EXTERNAL:MIGRATION`. **Reconciliation** (balances vs
  ledger, and total debits = credits) runs hourly (differences logged as ERROR → ELK) and for admins at `/api/v1/ledger/reconciliation`
  (website: Bank admin → Ledger health).
- **Transfers** (account-service): optimistic locking (`@Version`) with retries; every attempt is recorded (`GET /api/v1/accounts/transfers`);
  limits per account type (savings/salary ₹1,00,000 per transfer and ₹2,00,000 a day; current ₹5,00,000 / ₹10,00,000) and fraud rules
  (first transfer to a new payee max ₹50,000; 3 transfers of ₹1,000+ to the same payee within 10 minutes; more than 5× the recent average
  above ₹25,000). A blocked transfer moves no money, is kept with its reasons, notifies the customer and answers 422 with the reasons.
  Send `Idempotency-Key` to make retries safe (the website does).
- **Bill payments as a saga** (payment-service, orchestrated by `PaymentSaga`): SCHEDULED until the due date, then
  `1 DEBIT` the account (account-service internal `POST /internal/accounts/{id}/debit`, reference `payment-<id>`) → DEBITED →
  `2 SETTLE` with the biller (port `BillerGateway`; `SimulatedBillerGateway` accepts up to a limit per biller, e.g. mobile ₹5,000, and
  billers listed in `payments.billers.offline` / env `PAYMENTS_BILLERS_OFFLINE` are unreachable) → PAID. If the biller rejects, or is
  still unreachable after 5 attempts, the saga compensates: REFUND_PENDING → `3 REFUND` (`POST /internal/accounts/{id}/refund`,
  reference `refund-payment-<id>`, checked against the original debit, reversing ledger journal) → REFUNDED. Insufficient funds at step
  1: FAILED, nothing moved. The state, a saga-log entry (`GET /api/v1/payments/{id}/steps`, "Details" on the website) and the
  notification are saved together after every step, so a crash resumes where it stopped; every remote step is idempotent, so resuming
  never debits or refunds twice. Outages leave the saga where it is for the next run (every 30 s).

**Website (CloudBank UI):** a sidebar + top-bar internet-banking layout (`react-frontend/src/layout`, pages in `src/pages`).
Real data: Dashboard, Accounts (open account), Transactions (filter, CSV), Transfers (by account number), Bill Payments
(payment-service, `SCHEDULED`), Customers, Employees, Notifications. Cards, Deposits, Loans and Investments use sample data from
`src/data/demoData.js` and say "Demo data" on screen. APIs behind them: account-service `GET/POST /api/v1/accounts`,
`POST /api/v1/accounts/transfer` (both balances in one DB transaction, history recorded in transaction-service via Feign before commit,
Kafka notifications to both customers); transaction-service `GET /api/v1/transactions?accountId=1,2`, `POST`; customer-service
`GET/POST/PUT /api/v1/customers`. The logged-in user's id (JWT `userId`) is the customer id.
**Ownership:** the gateway verifies the JWT and forwards `X-User-Id` / `X-User-Role` (client copies are always stripped). account-service
lists, opens and transfers from the caller's accounts only (another customer's account answers 404); transaction-service shows history
for accounts the caller owns (asks account-service via Feign) and accepts `POST` only from inside the cluster (403 when it came through
the gateway); payment-service lists, schedules and cancels payments of the caller's accounts only (owners from account-service);
notification-service returns only the caller's own notifications. Without `X-User-Id` these services answer 401.
**Admin role:** registration always gives `ROLE_USER`. Each environment has one bank admin, user `bankadmin`, password in Vault
`secret/banking/<env>/auth` (`admin_password`; also `~/.config/banking-e2e/admin-<env>`), which auth-service creates or updates at startup
(`APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD`). customer-service and employee-service require `ROLE_ADMIN` (403 for customers);
common-service master data is readable by all and changeable by admins only. The website shows the "Bank admin" menu (Customers,
Employees) only to admins. The smoke test logs in as the admin and checks admin routes give 200 to it and 403 to a customer.

**Central logging (ELK) and log tracing:** `./scripts/elk.sh` installs the ECK operator (3.5.0) and Elastic 9.5.5 in namespace
`logging` (`elk/`): Filebeat (DaemonSet) reads every container log in sit, oat, ingress-nginx and cert-manager → Logstash parses the
services' JSON lines into `service`, `log_level`, `trace_id`, `span_id`, `logger`, `env` → Elasticsearch (`logstash-banking-YYYY.MM.dd`,
kept 3 days) → Kibana at https://kibana.banking.localhost. Every request gets one trace id (Micrometer Tracing) that travels through the
gateway, HTTP and Feign calls and Kafka, so `trace_id : "<id>"` in Kibana shows one request in every service; the gateway returns it as
`X-Trace-Id`. `./scripts/log-check.sh sit` proves it end to end (a real transfer's trace must reach Elasticsearch from api-gateway,
account-service, transaction-service and notification-service, and every Deployment must be shipping logs); the SIT pipeline runs it as
stage 9 (warning only). The `elastic` password is also in Vault `secret/ci/elastic`. Memory: about 7 GiB for the ELK pods (Elasticsearch 3, Kibana 2, Logstash 1.5, Filebeat 0.6); minikube has 20 GB.

**Sample data:** `./scripts/seed-data.sh <env>` fills every page through the real APIs: countries, 12 bank customer records and 8
employees (as `bankadmin`), and 5 demo customers with savings and salary/current accounts, 10 transfers between them and scheduled bill
payments (so transactions and notifications exist). Re-running keeps existing data.

**HTTPS / certificates:** a local root CA (`~/.config/banking-e2e/ca.crt` + `ca.key`, also in Vault `secret/ci/ca`, valid 10 years, made by
`scripts/support-services.sh`) is loaded into cert-manager as the ClusterIssuer `banking-ca` (`./scripts/certificates.sh`). Every deploy
ensures the Certificate `banking-tls` for `<env>.banking.localhost` (90 days, ECDSA, renewed by cert-manager 30 days before expiry) and
the frontend's Ingress serves it. Validity is checked three ways: each smoke test fetches the site over HTTPS verifying the chain, host name
and dates like a browser (and the http → https redirect), the playbook fails if the certificate isn't Ready or has under 14 days left
(`cert_min_days`), and the Jenkins job `banking-cert-check` (`Jenkinsfile.certs`, `scripts/cert-check.sh`) checks every environment daily
at about 07:00, including that the ingress serves exactly that certificate. Browsers trust it after `./scripts/certificates.sh trust`
(adds the CA to the login keychain; macOS asks for your password).

**After a Mac or Docker Desktop restart:** minikube and the forwarders come back on their own (check with `minikube status`). Run
`./scripts/support-services.sh`, because Vault dev mode loses its secrets and every deploy reads them. A new minikube cluster also needs
`./scripts/certificates.sh` (cert-manager + the CA issuer). If a forwarder is missing, re-run
`./scripts/registry.sh` / `./scripts/ingress.sh`.

**Remove an environment:** `kubectl delete namespace oat`, then delete its `Released` PersistentVolumes and
`minikube ssh -- sudo rm -rf /tmp/hostpath-provisioner/oat`. minikube's provisioner never deletes them, and it names the data folder after
the namespace and claim, so the next deploy would otherwise reuse the old databases.

## Phases

Get each phase working before starting the next. The "Done when" line is the check for each one.

### Phase 1: Toolchain and cluster sizing

- Docker Desktop: **16 GB** RAM (`MemoryMiB` 16384): minikube's 12 GB plus SonarQube, Vault and the forwarders. The Docker VM keeps
  its whole allocation once used, so more is worse: at 32 GB the Mac stalled, and at 22 GB (with both environments booting, Chrome and
  VS Code) macOS ran out of memory (load 280+, swap full, etcd timing out) and had to be restarted.
- minikube: **12 GB / 6 CPUs, Docker runtime**. `--container-runtime=docker` is required, because newer minikube versions default to containerd,
  and `build-images.sh` builds inside the node's Docker daemon. The script now refuses to run on any other runtime.
  `minikube start --driver=docker --container-runtime=docker --kubernetes-version=v1.35.1 --cpus=6 --memory=12g --addons=ingress,metrics-server`
  (v1.35.1's Docker-runtime image bundle is already cached on this Mac. v1.37's took minutes per 20 MB to download.)
- After creating the cluster, run `./scripts/registry.sh` and `./scripts/ingress.sh`. Don't enable the minikube `registry` add-on (see Phase 2).
- Optional: `brew install hashicorp/tap/vault`. The `kubernetes.core` collection and the Python `kubernetes` library are already installed.

**Memory budget:** each environment runs one shared MySQL, one Postgres and one Kafka, instead of 7 dedicated DBs, plus the 10 services at
256–512 Mi each with `-XX:MaxRAMPercentage=60`. That's about 5 GB per environment, so `sit` and `oat` run together in the 12 GB cluster.

**Done when:** `kubectl get pods -n kube-system` shows `registry-*` and `ingress-nginx-*` running.

### Phase 2: Local registry

The registry is a **`registry:2` Deployment inside minikube** (`k8s/registry.yaml`, set up by `scripts/registry.sh`). It stores images on a PVC, so they survive restarts, and it binds the node's hostPort 5000, so the cluster pulls from `localhost:5000` with no insecure-registry setup. Port 5000 on macOS is taken by the AirPlay Receiver, which is why the Mac uses 5001.
*(I first used the minikube `registry` add-on. It keeps images in the container filesystem, so every pushed image was lost when Docker Desktop restarted. `scripts/registry.sh` disables it.)*

- Inside the cluster, images are `localhost:5000/<image>:<sha>`.
- From the Mac (cosign, helm push, curl), use `localhost:5001`. The `registry-forward` socat container on the `minikube` Docker network forwards it to the node's port 5000. It restarts with Docker. `kubectl port-forward` hung, and minikube's own published port changes on every restart.
- **Cleanup** (`scripts/cleanup-images.sh`, pipeline stage 8): keeps the newest 2 distinct images of each service (current + one backup; rebuilds of unchanged code are the identical image and count once), `latest`, and anything `sit`/`oat` runs. Older builds and their cosign signatures are deleted, then `registry garbage-collect` frees the layers (never with `--delete-untagged`: cosign v3 keeps each signature as an untagged manifest under the `sha256-<digest>` tag, and registry 2.8 would delete it). Unused local copies in minikube's Docker are removed too. `DRY_RUN=1` previews.
- Fix the problems listed above: images get the registry prefix and SHA tags, `pullPolicy: IfNotPresent`, and auth-service gets added.

**Done when:** one service is built, pushed, and pulled by a pod in `sit` from `localhost:5000`.

> **Status (2026-11-30): done.** Ingress is enabled and the persistent registry is running (images survive a registry restart). `./build-images.sh discovery-server` pushed
> `localhost:5000/springbootapps-discovery-server:4a0497f15585`, and a pod in `sit` pulled it from the registry and is running.
> To get this working in `sit`, the `global-infrastructure-config` ConfigMap was copied into `sit` by hand
> (`sed 's/namespace: backend/namespace: sit/' helm-charts/global-config.yaml | kubectl apply -f -`).
> Its URLs still point at the `backend`/`db` namespaces. Per-environment config belongs to Phase 6.
> `load-images.sh` is no longer needed now that images are pushed to the registry. *(It has been removed.)*

### Phase 3: Supporting services (Docker, outside the cluster)

- **SonarQube:** `docker run -d --name sonarqube -p 9000:9000 sonarqube:community`. Create a token and store it as the repo secret `SONAR_TOKEN`.
- **Vault (dev):** `docker run -d --name vault -p 8200:8200 -e VAULT_DEV_ROOT_TOKEN_ID=root hashicorp/vault`.
  Put the DB passwords at `secret/banking/sit/*` and `secret/banking/oat/*`. The pipeline reads them with `hashicorp/vault-action` and Ansible writes them as k8s Secrets. No passwords go in values files.
- **Cosign keys:** `cosign generate-key-pair`. Store `cosign.key` + password in Vault (or as repo secrets). Commit `cosign.pub`.

**Done when:** SonarQube opens at `localhost:9000` and `vault kv get secret/banking/sit/db` returns a value.

> **Status (2026-11-30): done.** `./scripts/support-services.sh` starts SonarQube (`:9000`) and Vault dev (`:8200`, token `root`) on Docker Desktop.
> It sets the Sonar admin password and creates a CI token, generates the cosign key pair, and seeds Vault with
> `secret/banking/{sit,oat}/{db,auth}`, `secret/ci/cosign` and `secret/ci/sonar`. Secrets live in `~/.config/banking-e2e/` (0700).
> Re-run the script after every Docker restart, because Vault dev mode keeps everything in memory.
> Sonar login: user `admin`, password from `pbcopy < ~/.config/banking-e2e/sonar-admin-password`.
> Docker Desktop memory is capped at 16 GB. At 32 GB (all of the Mac's memory), the Mac stalled.
> Cosign was tested on `discovery-server:ac412dc6ac28`: signed with `--tlog-upload=false` (nothing goes to the public Rekor log)
> and verified with `cosign verify --key cosign.pub --insecure-ignore-tlog=true --allow-insecure-registry localhost:5001/...@sha256:...`.

### Phase 4: Self-hosted runner

- Repo → Settings → Actions → Runners → New self-hosted runner (macOS, ARM64). Install it as a service: `./svc.sh install && ./svc.sh start`.
- Labels: `self-hosted, macOS, minikube`.
- **Security:** the repo is public. A self-hosted runner on a public repo can run code from fork PRs on your Mac. Set "Require approval for all outside collaborators" and run the deploy workflow only on `push` / `workflow_dispatch`, never on `pull_request` from forks.

**Done when:** a hello-world workflow on `runs-on: [self-hosted, minikube]` prints `kubectl get ns`.

> **Status (2026-11-30): done.** Runner `mac-minikube` (v2.338.2, labels `self-hosted, macOS, ARM64, minikube`) is installed in
> `~/actions-runner/spring-docker-kuber-cicd` and runs as a launchd service (`./svc.sh status|stop|start`).
> The fork requires approval for workflow runs from all outside contributors, and the default workflow token is read-only.
> Removed: `Jenkinsfile`, `Dockerfile.jenkins`, `docker-compose-jenkins.yml`, `jenkins-setup.md`, `load-images.sh`, and the old workflows.
> Later removed with the rest of the unused files (2026-12-01): `.github/`, `.gitlab-ci.yml`, the old `deploy-*.sh` /
> `install-*.sh` scripts, `docker-compose.yml`, and the unused charts (`springbootapp-chart`, `springbootapp-backend`, `springbootapp-db`,
> `dedicated-db`, `helm-charts/environments`, loose `helm-charts/*.yaml`). CI/CD is Jenkins only.

### Phase 5: CI workflow (`.github/workflows/ci.yml`)

Runs on push to `local-e2e-pipeline` / `master`. Steps, in fail-fast order:

1. `gitleaks detect` (secrets)
2. `./mvnw -B verify` (build + tests)
3. `mvn sonar:sonar` → wait for the quality gate
4. `trivy fs --severity HIGH,CRITICAL .` (dependency scan)
5. `checkov -d helm-charts --framework helm,dockerfile`
6. `docker build` per service (matrix), tagged `${{ github.sha }}`
7. `trivy image --exit-code 1 --severity CRITICAL`
8. push to the registry, then `cosign sign --key ...` each image
9. `helm package` + `helm push oci://localhost:5001/charts`

Start with steps 2, 6 and 8 only, then add the scanners one at a time. Set each new scanner to soft-fail (`continue-on-error`) at first, and make it a hard gate once it's clean.

**Done when:** a push produces signed, SHA-tagged images in the registry and a green run.

> **Status (2026-11-30): build → push → sign in place** (`.github/workflows/ci.yml`). The scanners are not added yet.
> - Maven builds every jar once on the runner (Java 17 via `java_home -v 17`, because the Mac's default is 25). Then `PREBUILT=1 ./build-images.sh`
>   packages each jar with the module's own Dockerfile. That takes seconds per image, compared with 10+ minutes when Maven runs inside Docker.
> - `build-images.sh` writes `image@digest` lines (`IMAGES_FILE`). `scripts/sign-images.sh` signs and then verifies each one, and the list is uploaded
>   as the `images-<sha>` artifact for CD.
> - Signing key: read from Vault when the repo secret `VAULT_TOKEN` is set, otherwise from `~/.config/banking-e2e` on the runner.
> - employee-service's `contextLoads` test needed a live Postgres. It now uses H2 (test scope, `src/test/resources/application.yml`).
> - Added `react-frontend/.dockerignore`, so the Mac's `node_modules` no longer gets copied into the image.

### Phase 6: Ansible deploy

- `ansible/deploy.yml`, called with `-e env=sit|oat -e tag=<sha>`:
  1. `cosign verify` every image (stop if any image isn't signed)
  2. read secrets from Vault, then create/update k8s Secrets
  3. `kubernetes.core.helm` for the DB layer, then backend, then frontend, using `helm-charts/environments/<env>/*.yaml`
  4. wait for rollouts, then smoke-test through the gateway (`/actuator/health`, plus one call per service)
- Create `helm-charts/environments/oat/` and fill in `sit/` for every service.

**Done when:** `ansible-playbook ansible/deploy.yml -e env=sit -e tag=<sha>` deploys from the terminal with no pipeline.

> **Status (2026-12-01): done.** Run it from `ansible/`: `ansible-playbook deploy.yml -e env=sit -e tag=<12-char sha from CI>`.
>
> **How it works**
> - **Self-contained environments:** each namespace gets `helm-charts/env-infra`: one MySQL (account, transaction, notification, payment and common DBs), one Postgres
>   (customer, employee and auth DBs), a single-node Kafka, and the `global-infrastructure-config` ConfigMap. Services reach each other by plain
>   in-namespace names (`mysql`, `postgres`, `kafka:9092`, `discovery-server`, `api-gateway`), so `sit` and `oat` use identical config.
>   The single source of truth for what gets deployed is `ansible/group_vars/all.yml`. The old `helm-charts/environments/sit|prod` files aren't used.
> - **Signed and pinned:** every image's digest at the tag is resolved and `cosign verify`'d against `cosign.pub` *before* anything touches the cluster.
>   Deployments then use `image@sha256:…`, not the tag (`image.digest` in the three charts).
> - **Secrets from Vault:** each environment has random DB passwords (`scripts/support-services.sh`) and its own JWT secret. They become the Secrets
>   `mysql-credentials`, `postgres-credentials`, `<service>-secrets` and `springbootapp-auth-secrets`, loaded through `secretRef`. No passwords are in values files.
> - **Smoke test** (a Job in the namespace): each service's own `/actuator/health` must return `200`, which includes its database check. Then it
>   registers a user, logs in through the gateway, and calls every route with the JWT. A `401` there means the gateway and auth-service disagree on the JWT secret.
>   Last, it takes the browser's path: the ingress controller with the host `<env>.banking.localhost` must return the React page, and a
>   login through it (frontend nginx → gateway → auth-service) must return a token.
> - **Website:** the frontend chart's Ingress gets the host `<env>.banking.localhost` (`web_host` in `group_vars/all.yml`), so each
>   environment has its own URL. `scripts/ingress.sh` makes it reachable from the Mac.
>
> **Verified (2026-12-01, `sit`, tag `95a3b3e290e5`):** an upgrade of all 12 releases, one at a time, passed the smoke test with every
> service `UP`. A repeat run with nothing changed left every Helm revision as it was (`changed` only for the smoke-test Job, which is recreated
> each run). A wrong cosign key stopped the deploy before anything was touched. The site loads at http://sit.banking.localhost, and
> register/login through it return a JWT.
> After a Mac restart the frontend may restart a few times: its nginx resolves `api-gateway` at startup and exits until cluster DNS is back.
>
> **Fixes made on the way**
> - **JWT secret:** the gateway hard-coded its JWT secret, so it would reject tokens signed with a per-environment secret. It now reads `jwt.secret` (`JWT_SECRET`).
> - **Wrong ports and addresses:** the gateway's employee route pointed at port 8080, but the service listens on 8086. The frontend's nginx proxied `/api` to a service that doesn't exist
>   (`api-gateway-springbootapp-chart.backend…:8081`). It now uses `api-gateway:8080`.
> - **Silent no-op upgrades:** without the `helm diff` plugin, `kubernetes.core.helm` only upgrades when the chart version or the passed `values` change. Template-only
>   edits were silently skipped, and `values_files` made every re-run upgrade for nothing. Now each chart's file hash is passed as `chartFingerprint`, and
>   the values files are merged into `values`.
> - **CPU starvation on 6 CPUs:** starting 10 JVMs at once starved the node. Probe timeouts (exec probes default to 1 s) restarted MySQL and
>   Postgres, failed DB readiness gave apps "connection refused", and liveness killed healthy services, even in the *other* environment. Fixes:
>   - services deploy **one at a time**, each waiting until Ready
>   - a **startup probe** gives up to ~6.5 min to boot
>   - liveness waits ~2 min (6 × 20 s, 10 s timeout) before a restart
>   - the DB probes are **TCP** checks
>   - there's **no CPU limit** on services (0.5 CPU made boots take minutes)
>   - heap is set by `-XX:MaxRAMPercentage=60`
> - **Smoke test gaps:** account, customer and transaction have **no REST controllers on master**, so their gateway routes return `404`. Their direct `/actuator/health` checks (with the DB) prove they're up.

### Phase 7: CD stages and approvals (`.github/workflows/cd.yml`)

- Create GitHub Environments `sit` (no reviewers) and `oat` (required reviewer: you). These are free on public repos.
- `deploy-sit` → runs the Ansible playbook → smoke tests.
- `deploy-oat` → `needs: deploy-sit` and `environment: oat` (waits for approval) → same playbook.
- Trigger: `workflow_run` after CI succeeds, or `workflow_dispatch` with a tag input for redeploys and rollbacks.

**Done when:** a commit flows CI → SIT automatically, stops for approval, and then reaches OAT.

> **Status (2026-12-01): built as one multi-stage workflow instead of a separate `cd.yml`.** GitHub only runs `workflow_run`- and
> `workflow_dispatch`-triggered workflows from the **default branch**. On the fork that's `master`, which doesn't have these workflows, so a separate
> `cd.yml` would never trigger. `.github/workflows/ci.yml` ("CI/CD") is now the same shape as an Azure DevOps multi-stage pipeline:
> `build-push-sign` → **Deploy to SIT** (automatic) → **Deploy to OAT** (waits for approval). Each deploy job runs
> `ansible/deploy.yml` for its environment with the build's tag, and writes the play recap and smoke-test lines to the run summary.
> - **Environments** (fork Settings → Environments): both `sit` and `oat` deploy only from `local-e2e-pipeline` or `master`. `oat` requires approval
>   from `rameshamutha`, and self-approval is allowed because you're the only collaborator.
> - **To approve:** Actions → the run → **Review deployments** → tick `oat` → Approve and deploy. The run can wait up to 30 days.
> - **Environment URLs:** each deploy job sets its environment's website URL, so the run graph and the Deployments page link straight to it.
> - **Concurrency:** only the build is cancelled by a newer push. A deploy is never stopped part-way. If a newer run is waiting to deploy the same
>   environment, it replaces the older waiting one, so the newest commit wins.
> - **Redeploy or roll back:** re-run the deploy job of an older green run, which uses that run's tag. Or, on the Mac:
>   `cd ansible && ansible-playbook deploy.yml -e env=sit -e tag=<older tag>`. Either way, the signatures are verified again first.
>
> **Update (2026-12-01): the pipeline moved to a local Jenkins**, to see and monitor every step as its own stage. The GitHub workflow
> is switched off (`gh workflow disable "CI/CD"`), and the file is kept as the GitHub version of the same flow.
> - **Jenkins:** http://localhost:9090. It's the Jenkins LTS from Homebrew, run as the launchd agent `local.jenkins` with the existing
>   `~/.jenkins` (same users and old jobs). `./scripts/jenkins.sh` sets it up or repairs it: it backs up the config once to
>   `~/.jenkins-config-backup.tgz`, updates the plugins (`jenkins/plugins.txt` plus everything already installed), creates the jobs from
>   `jenkins/job.xml.tmpl`, uses 4 executors, and starts each new job's first build so polling has a baseline.
> - **One job per group, deploying only what changed** (update 2026-12-01). The jobs share the `Jenkinsfile`; the job name picks the group,
>   and each job only starts for pushes that touch its folders:
>
>   | Job | Starts for changes in | Components |
>   |---|---|---|
>   | `banking-backend` | the 10 service folders, `helm-charts/banking-service`, `helm-charts/springbootapp-auth`, `pom.xml`, `mvnw`, `.mvn/` | each service on its own |
>   | `banking-frontend` | `react-frontend/`, `helm-charts/springbootapp-frontend/` | `react-frontend` |
>   | `banking-infra` | `helm-charts/env-infra/` | `infra` (MySQL, Postgres, Kafka, shared config) |
>
>   Stage 2 diffs the commit against the job's last successful build and maps files to components: a service folder means that service;
>   `pom.xml`/`mvnw`/`.mvn` mean every backend service; `helm-charts/banking-service` means every service except auth. A job's first build
>   deploys all of its components. **Build with Parameters → `COMPONENTS`**: `all`, or a list like `api-gateway,payment-service`.
>   Pipeline, Ansible or docs-only changes start no job: run one by hand to apply them. The old all-in-one job `banking-cicd` is disabled.
> - **Pipeline:** 1 Checkout → 2 Detect changes → 3 Maven build + tests (`-pl <changed modules> -am`) → 4 Build + push images (only those)
>   → 4 SonarQube quality gate → 5 Build + push images → 6 Sign → 7 Deploy SIT → 8 Smoke test SIT → 9 Clean up old images.
>   Stages with nothing to do show as skipped. Deploys run `ansible/deploy.yml -e components=...`: only those Helm releases change, and the
>   rest keep their image. A component missing from the environment (e.g. an empty OAT) is added too, with the version SIT runs. The smoke
>   test always checks the whole environment.
> - **SonarQube (stage 4, update 2026-12-01):** `scripts/sonar-scan.sh` analyses only the changed components, one Sonar project each
>   (`banking-<component>`, e.g. http://localhost:9000/dashboard?id=banking-api-gateway): backend modules with the Sonar Maven plugin
>   (`-f <module>/pom.xml`, after the Maven build), `react-frontend` with `sonar-scanner` (`brew install sonar-scanner`, needs Node.js).
>   Each waits for the **Sonar way** quality gate. `SONAR_GATE = 'warn'` in the Jenkinsfile: a failed gate marks the stage unstable
>   (yellow) and SIT still deploys; set it to `'block'` to stop the build once existing issues are fixed. Token: `~/.config/banking-e2e/sonar-token`.
>   **Coverage:** JaCoCo (root `pom.xml`, all modules) attaches to the unit tests and writes `target/site/jacoco/jacoco.xml` during
>   `verify`; the Sonar Maven plugin imports it. Every module has unit tests (JUnit 5 + Mockito + MockMvc,
>   `spring-boot-starter-test` from the root pom; no database, Kafka or Eureka needed): 100% of lines, with the `*Application`
>   launchers excluded (`sonar.coverage.exclusions`). auth-service's test runs the real SecurityConfig, BCrypt and JWT signing.
>   "Sonar way" requires 80% coverage on new code, so new code needs tests to keep stage 4 green. Frontend: Vitest + React Testing Library (`npm run test:coverage` in
>   `react-frontend/`, stage "3 Frontend tests") writes `coverage/lcov.info` for Sonar and `test-results/junit.xml` for Jenkins.
> - **What runs where:** the ConfigMap `release-record` in each namespace, one entry per component, `<tag> <digest>`:
>   `kubectl get cm release-record -n sit -o yaml`. The build name shows the commit, the description the components.
> - **Trigger:** Jenkins polls GitHub every 2 minutes, because GitHub can't reach this Mac for webhooks.
> - **Two levels: SIT and OAT (update 2026-12-01).** The three jobs above are the **SIT level**: every push builds and deploys the
>   changed components to SIT, nothing else. The **OAT level** is a separate job, **`banking-oat`** (`Jenkinsfile.oat`), started by hand
>   only (no polling, no approval prompt): **Build with Parameters** → `COMPONENTS` = `all` (default) or a list → it deploys to OAT exactly
>   the image each component runs in SIT (tag and digest from SIT's `release-record`, signatures verified again), then smoke-tests OAT.
>   It never rebuilds, so OAT gets the same bytes SIT tested. Stages: 1 Checkout → 2 What SIT runs → 3 Deploy OAT → 4 Smoke test OAT.
> - **Where to look:** each job's **Stage View** (one column per stage, one row per build, with times); a build's **Pipeline Overview**
>   (stage graph, with each step's log); **Test Result**; **Artifacts** → `images.txt` (the signed digests).
> - **Concurrency:** the `deploy-sit`, `deploy-oat` and `registry` locks are shared by all jobs, so one deploy per environment at a time.
>   Within a job, milestones make the newest build win: an older build still waiting for its turn is aborted once a newer
>   one passes the same point. A deploy that has started is never interrupted.
> - **Roll back:** run `ansible-playbook deploy.yml -e env=<env> -e tag=<older tag> -e components=<list>` while that image is still kept
>   (the newest 2 distinct images of each service are).

### Phase 8 (optional): Extras

- An unsigned-image admission check: Kyverno or policy-controller with `cosign.pub`.
- Monitoring/ELK. The `cicd-docker-k8s-helm-argocd` branch already has this work, so cherry-pick it instead of rewriting.
- ArgoCD (also on that branch) as an alternative to the Ansible deploy step.

## Suggested order of work

| # | Task | Phase |
|---|------|-------|
| 1 | Remove committed jars, fix `.gitignore` | cleanup |
| 2 | Fix `deploy-all.sh` `$HELM`, add auth-service to scripts and charts | 2 |
| 3 | Enable registry and ingress addons, switch charts to registry + SHA tags | 1–2 |
| 4 | Start SonarQube and Vault, generate cosign keys | 3 |
| 5 | Register the self-hosted runner, delete the old workflows and Jenkinsfile | 4 |
| 6 | `ci.yml`: build → push → sign | 5 |
| 7 | Ansible playbook plus sit/oat values | 6 |
| 8 | `cd.yml` with environments and approval | 7 |
| 9 | Add the scanners to CI one by one | 5 |
