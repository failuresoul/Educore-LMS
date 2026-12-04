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
