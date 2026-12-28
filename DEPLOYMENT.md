# Placement Setu — Deployment & DevOps Guide

Complete step-by-step guide to auditing, packaging, containerizing, running on local Kubernetes, and deploying **Placement Setu** publicly.

> **Security Rule:** Never commit `.env`, `k8s/secret.yaml`, `secret.txt`, `secret.b64`, or uploaded resumes (`backend/data/`). All secrets must be supplied only via environment variables or untracked secret files.

---

## Architecture Overview

- **Backend:** Spring Boot 3.2.5 (Java 17 target / Java 21 runtime, Maven, port `8080` / `${PORT:8080}`)
- **Database:** PostgreSQL (local for dev/K8s, **Supabase Session Pooler** for production)
- **Frontend:** React + Vite (`frontend/`)
- **Public Production Stack:**
  - **Database:** Supabase (Free Managed PostgreSQL)
  - **Backend:** Render (Docker Web Service, `prod` profile)
  - **Frontend:** Firebase Hosting

---

## Phase 1 — Security Audit (Read-Only)

Scan both the working directory and git history before building or deploying.

```powershell
# Scan current files (secrets masked)
gitleaks dir . --redact -v

# Scan full git commit history (secrets masked)
gitleaks git . --redact -v

# Verify sensitive files were never tracked in git
git ls-files | Select-String -Pattern "\.env$|secret\.yaml|secret\.txt|secret\.b64|\.pem$|\.key$|\.p12$|data/resumes"
```

- **What it does:** Detects leaked API keys, tokens, passwords, or tracked secret files.
- **Why:** Ensures no credentials or personal data are exposed in git or Docker images.

---

## Phase 2 — Protect Configuration & Ignore Rules

1. `.gitignore` excludes `.env`, `.env.*` (except `.env.example`), `k8s/secret.yaml`, `secret.txt`, `secret.b64`, `target/`, and `backend/data/`.
2. `.dockerignore` and `backend/.dockerignore` exclude `.env`, `k8s/secret.yaml`, `secret.txt`, `secret.b64`, `target/`, `.git/`, `node_modules/`, and `data/`.
3. `backend/src/main/resources/application.yml` uses `${VARIABLE}` placeholders for all credentials (`DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `GEMINI_API_KEY`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `MAIL_PASSWORD`).

---

## Phase 3 — Executable JAR (Local Build & Run)

```powershell
cd backend

# 1. Run unit tests and build executable JAR
mvn clean package
```

- **What it does:** Compiles source code, runs JUnit tests, and packages `target/placement-setu-backend-1.0.0.jar`.
- **Why:** Verifies code and tests pass before containerization.

```powershell
# 2. Load local .env into the current PowerShell session (never print secrets) and run JAR
Get-Content ..\.env | ForEach-Object {
  if ($_ -match '^\s*([^#][^=]*)=(.*)$') {
    [System.Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}
java -jar target\placement-setu-backend-1.0.0.jar
```

```powershell
# 3. Verify health endpoint in a second terminal
curl.exe http://localhost:8080/actuator/health
```

- **Expected:** `{"status":"UP"}` (requires local PostgreSQL running).

---

## Phase 4 — Docker (Multi-Stage & Non-Root)

Files:
- `backend/Dockerfile`: Multi-stage build (`maven:3.9-eclipse-temurin-21-alpine` -> `eclipse-temurin:21-jre-alpine`) running as non-root `appuser`.
- `docker-compose.yml`: Reads secrets from `.env` at runtime.

```powershell
# Build and start container in background
docker compose up --build -d

# Check status and logs
docker compose ps
docker compose logs --tail 30 backend

# Test API
curl.exe http://localhost:8080/actuator/health
```

Verify no secrets were baked into the image:

```powershell
docker history placement-setu-backend:latest --no-trunc
docker run --rm --entrypoint sh placement-setu-backend:latest -c "ls -la /app"
```

- **Why:** Confirms `.env` and secret files are absent from every image layer and `/app`.

---

## Phase 5 — Local Kubernetes

Manifests in `k8s/`:
- `k8s/configmap.yaml`: Non-secret config (`SPRING_PROFILES_ACTIVE=prod`, `DB_HOST`, `DB_PORT`, etc.)
- `k8s/secret.example.yaml`: Placeholder template (safe to commit)
- `k8s/deployment.yaml`: 3 replicas, resource requests/limits, `startupProbe`, `readinessProbe`, and `livenessProbe` on `/actuator/health` (`timeoutSeconds: 5`)
- `k8s/service.yaml`: `ClusterIP` service on port `80` -> `8080`

```powershell
# 1. Confirm you are targeting a LOCAL cluster before applying anything
kubectl config current-context

# 2. Create your local untracked secret file from the example and fill values manually
Copy-Item k8s\secret.example.yaml k8s\secret.yaml

# 3. Stop Docker Compose if port 8080 is in use
docker compose down

# 4. Apply manifests
kubectl apply -f k8s\configmap.yaml
kubectl apply -f k8s\secret.yaml
kubectl apply -f k8s\deployment.yaml
kubectl apply -f k8s\service.yaml

# 5. Wait for all 3 pods to reach 1/1 Running
kubectl get pods

# 6. Forward service port and test
kubectl port-forward svc/placement-setu-service 8080:80
curl.exe http://localhost:8080/actuator/health
```

---

## Phase 6 — Public Deployment (Supabase + Render + Firebase)

### 1. Database — Supabase (PostgreSQL)
1. Create a free project in **Asia-Pacific** (disable Data API since Spring Boot owns the REST API).
2. Open **Connect -> Direct -> Method: Session pooler** (IPv4-compatible for cloud containers).
3. Note `DB_HOST`, `DB_PORT` (`5432`), `DB_NAME` (`postgres?sslmode=require`), `DB_USERNAME` (`postgres.<project-ref>`), and `DB_PASSWORD`.

### 2. Backend — Render (Docker Web Service)
- **Root Directory:** `backend`
- **Runtime:** `Docker`
- **Region:** `Singapore`
- **Health Check Path:** `/actuator/health`
- **Spring Profile:** `backend/src/main/resources/application-prod.yml` sets `server.port: ${PORT:8080}`, `server.forward-headers-strategy: framework`, disables stack traces in responses, and disables actuator mail health checks.
- **Required Render Environment Variables (set in Render Dashboard only):**
  - `SPRING_PROFILES_ACTIVE=prod`
  - `JAVA_TOOL_OPTIONS=-Xmx350m -XX:+UseSerialGC` (fits 512 MB free tier)
  - `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=8`
  - `DB_HOST`, `DB_PORT=5432`, `DB_NAME=postgres?sslmode=require`, `DB_USERNAME`, `DB_PASSWORD`
  - `JWT_SECRET` (randomly generated 32+ char secret)
  - `GEMINI_API_KEY`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `MAIL_ENABLED`
  - `CORS_ALLOWED_ORIGINS` (comma-separated Firebase Hosting URLs)
  - `APP_BASE_URL` (Firebase Hosting URL)
  - *(Optional for shared-Wi-Fi classroom testing)*: `APP_RATE_LIMIT_GLOBAL=1000`, `APP_RATE_LIMIT_AUTH=120`, `APP_RATE_LIMIT_PUBLIC=600`, `APP_RATE_LIMIT_MUTATION=400`, `APP_RATE_LIMIT_RESUME=60`

### 3. Google OAuth2 Redirect URI
In Google Cloud Console -> **Credentials -> OAuth 2.0 Client -> Authorized redirect URIs**, add:
```text
https://<your-render-service>.onrender.com/login/oauth2/code/google
```

### 4. Frontend — Firebase Hosting
```powershell
cd frontend
Set-Content -Path .env.production -Value "VITE_API_BASE_URL=https://<your-render-service>.onrender.com"
npm run build
firebase deploy --only hosting
```

### 5. Post-Deploy Security Verification
```powershell
curl.exe -i https://<your-render-service>.onrender.com/actuator/health   # Expect 200 UP
curl.exe -i https://<your-render-service>.onrender.com/actuator/env      # Expect 401/403
curl.exe -i https://<your-render-service>.onrender.com/swagger-ui.html   # Expect 401/403
curl.exe -i https://<your-render-service>.onrender.com/.env              # Expect 404
```
