# EduCore Learning Management System

Backend REST API for **EduCore LMS**, built with Java 21 and Spring Boot 3.x.

## Team Members
- **Nurul Absar Shadik** (Lead)
- **Sufian**
- **Farhad**

## Run with Docker

### Prerequisites
- [Docker](https://docs.docker.com/get-docker/) and Docker Compose v2 (`docker compose`)

### Quick Start (Fresh Clone)
1. Copy the example environment file (contains local-only dummy defaults; **change all secrets before production**):
   ```bash
   cp .env.example .env
   ```
2. Build and start PostgreSQL (`db`) and the Spring Boot API (`app`):
   ```bash
   docker compose up --build
   ```
   Or run in detached mode:
   ```bash
   docker compose up --build -d
   ```

### Verify the Deployment
- **Container status & health:**
  ```bash
  docker compose ps
  ```
  Both `db` and `app` should report `(healthy)`.
- **Actuator health endpoint:**
  ```bash
  curl http://localhost:8080/actuator/health
  ```
  Expected response: `{"status":"UP"}`
- **Swagger UI / OpenAPI docs:**
  Open `http://localhost:8080/swagger-ui/index.html` in your browser.

### Useful Commands
- View live logs:
  ```bash
  docker compose logs -f app
  ```
- Stop containers (preserves `pgdata` and `uploads` volumes):
  ```bash
  docker compose down
  ```
- Stop containers and wipe database & uploaded files:
  ```bash
  docker compose down -v
  ```

## CI/CD Pipeline

EduCore LMS uses GitHub Actions with a shared reusable test workflow (`.github/workflows/build-test.yml`), CI checks (`.github/workflows/ci.yml`), and automated production deployment to Render (`.github/workflows/deploy.yml`).

```mermaid
flowchart LR
    A["Feature Branch"] --> B["PR to develop (CI)"]
    B --> C["Review + Merge"]
    C --> D["PR develop to main (CI)"]
    D --> E["Merge to main"]
    E --> F["deploy.yml"]
    F --> G["Tests (build-test.yml)"]
    G --> H["Render Deploy Hook"]
    H --> I["Health Check (/actuator/health)"]
```

- **CI (`.github/workflows/ci.yml`):** Runs on feature/fix/develop pushes and PRs to `develop` or `main`. Calls `.github/workflows/build-test.yml` (`build-and-test`) to execute `*Test` unit tests, `*IT` integration tests, JUnit PR reporting, `$GITHUB_STEP_SUMMARY`, and JaCoCo artifact upload, followed by `docker-build` to verify the `Dockerfile`.
- **CD (`.github/workflows/deploy.yml` — `CD - Deploy to Render`):** Runs on pushes to `main` (or manual `workflow_dispatch`). Re-runs `.github/workflows/build-test.yml`, triggers the Render Deploy Hook (`RENDER_DEPLOY_HOOK_URL`), and polls `${RENDER_APP_URL}/actuator/health` every 15 seconds for up to 10 minutes until `status` is `UP`. See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) for Render setup details.
