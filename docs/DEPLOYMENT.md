# EduCore LMS — Production Deployment Guide (Render)

This guide explains how to deploy **EduCore LMS** to [Render](https://render.com) using the included Docker multi-stage `Dockerfile` and `render.yaml` Blueprint, with deployments triggered by GitHub Actions after CI passes.

---

## Why Cloudinary Is Required in Production (Adapter Pattern)

Render's container filesystem is **ephemeral** — any files written to local disk (such as `./uploads` or `/app/uploads`) are permanently wiped whenever the service restarts, scales, or redeploys.

To prevent losing uploaded course materials and assignment submissions, EduCore LMS applies the **Adapter design pattern** (`com.educore.lms.storage.StorageService`):
- **Local / Docker dev (`FILE_STORAGE_TYPE=local`):** Uses `LocalFileStorageAdapter` to store files on disk.
- **Render production (`FILE_STORAGE_TYPE=cloudinary`):** Uses `CloudinaryStorageAdapter` to upload and serve files persistently via Cloudinary (`CLOUDINARY_URL`), with zero changes to business logic.

---

## Prerequisites

1. A [Render](https://render.com) account connected to your GitHub account.
2. A free [Cloudinary](https://cloudinary.com) account — copy your **API Environment variable** (`CLOUDINARY_URL`, formatted as `cloudinary://<api_key>:<api_secret>@<cloud_name>`) from the Cloudinary Dashboard.
3. The repository pushed to GitHub with `main` as the production branch.

---

## Option A: Deploy with Render Blueprint (`render.yaml`) — Recommended

### Step 1: Create the Blueprint
1. Log in to the [Render Dashboard](https://dashboard.render.com).
2. Click **New +** (top right) → **Blueprint**.
3. Connect your GitHub account (if not already connected) and select the **`Educore-LMS`** repository.
4. Set **Branch** to **`main`** and confirm Render detects **`render.yaml`**.
5. Give the Blueprint a name (e.g., `educore-lms-prod`).

### Step 2: Set Secret Environment Variables
Render automatically provisions:
- PostgreSQL database **`educore-db`** and injects its `DATABASE_URL` into **`educore-lms`** (parsed automatically into a JDBC URL by `DataSourceConfig` under the `prod` profile).
- **`JWT_SECRET`** (auto-generated via `generateValue: true`).
- **`SPRING_PROFILES_ACTIVE=prod`**, **`JPA_DDL_AUTO=update`**, **`JWT_EXPIRATION_MS=86400000`**, and **`FILE_STORAGE_TYPE=cloudinary`**.

Fill in the three prompted (`sync: false`) secret values:
| Variable | Description |
|---|---|
| `ADMIN_EMAIL` | Initial administrator login email (e.g., `admin@yourdomain.com`) |
| `ADMIN_PASSWORD` | Strong initial administrator password (minimum 8 characters) |
| `CLOUDINARY_URL` | Full Cloudinary connection URI (`cloudinary://<api_key>:<api_secret>@<cloud_name>`) |

Click **Apply** to create the database and web service.

### Step 3: Verify Auto-Deploy Is OFF
`render.yaml` sets `autoDeploy: false` so Render does not deploy untested commits directly. Confirm this in the UI:
1. Open the **`educore-lms`** web service in Render.
2. Go to **Settings** → **Build & Deploy**.
3. Verify **Auto-Deploy** is set to **No** (Off).

### Step 4: Connect Render Deploy Hook to GitHub Actions
1. In the **`educore-lms`** service, stay in **Settings** → scroll to **Deploy Hook**.
2. Copy the **Deploy Hook URL** (looks like `https://api.render.com/deploy/srv-xxxxx?key=yyyyy`).
3. Open your GitHub repository → **Settings** → **Secrets and variables** → **Actions**.
4. Click **New repository secret**:
   - **Name:** `RENDER_DEPLOY_HOOK_URL`
   - **Secret:** paste the Render Deploy Hook URL
5. Click **Add secret**.

Now GitHub Actions can trigger a production deploy only after CI (`build-and-test` + `docker-build`) passes on `main`.

---

## Option B: Manual Setup (New → Web Service from Docker)

If you prefer not to use a Blueprint:
1. **Create PostgreSQL:** Click **New +** → **PostgreSQL** → name it `educore-db` (Free plan) → copy its **Internal Database URL**.
2. **Create Web Service:** Click **New +** → **Web Service** → connect the GitHub repo → set:
   - **Name:** `educore-lms`
   - **Branch:** `main`
   - **Runtime:** `Docker` (uses `./Dockerfile`)
   - **Health Check Path:** `/actuator/health`
3. **Environment Variables:** Add:
   - `SPRING_PROFILES_ACTIVE=prod`
   - `DATABASE_URL=<Internal Database URL from step 1>`
   - `JPA_DDL_AUTO=update`
   - `JWT_SECRET=<strong random 32+ byte Base64 string>`
   - `JWT_EXPIRATION_MS=86400000`
   - `ADMIN_EMAIL=<your admin email>`
   - `ADMIN_PASSWORD=<strong admin password>`
   - `FILE_STORAGE_TYPE=cloudinary`
   - `CLOUDINARY_URL=cloudinary://<api_key>:<api_secret>@<cloud_name>`
4. **Settings → Build & Deploy:** Set **Auto-Deploy** to **No**, then copy the **Deploy Hook URL** into GitHub Actions secret `RENDER_DEPLOY_HOOK_URL` (same as Step 4 above).

---

## Verification After Deploy

1. **Health Check:**
   ```bash
   curl https://<your-service>.onrender.com/actuator/health
   ```
   Expected response (`200 OK`):
   ```json
   {"status":"UP"}
   ```
   *(Only `/actuator/health` and `/actuator/info` are exposed in `application-prod.yml`.)*
2. **Landing Page & Login:** Open `https://<your-service>.onrender.com/` and sign in with your configured `ADMIN_EMAIL` / `ADMIN_PASSWORD`.
3. **Swagger UI:** Open `https://<your-service>.onrender.com/swagger-ui/index.html`.
4. **File Upload Persistence Check:** Upload a course material as a teacher and confirm its returned URL points to `https://res.cloudinary.com/...`.

---

## Secondary Deployment: Railway (`railway.json`)

EduCore LMS can also be deployed using the **exact same `Dockerfile`**, `application-prod.yml`, `DataSourceConfig` (which parses Railway's `DATABASE_URL` into JDBC automatically), and `CloudinaryStorageAdapter` on [Railway](https://railway.app).

- **Secondary Live URL:** `https://educore-lms-production-b55cc05b.up.railway.app`

### Step 1: Create Project & PostgreSQL on Railway
1. Log in to [Railway](https://railway.app) with your GitHub account.
2. Click **New Project** → **Deploy from GitHub repo** → select **`Educore-LMS`** (branch **`main`**).
3. Railway automatically reads [railway.json](../railway.json) (`builder: DOCKERFILE`, `healthcheckPath: /actuator/health`).
4. Inside the same Railway project, click **+ New** → **Database** → **Add PostgreSQL**.

### Step 2: Configure Environment Variables on the `educore-lms` Service
Open the **`educore-lms`** service → **Variables** tab and add:

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DATABASE_URL` | `${{Postgres.DATABASE_URL}}` *(Railway reference variable)* |
| `JPA_DDL_AUTO` | `update` |
| `JWT_SECRET` | `<strong 32+ byte Base64 secret>` |
| `JWT_EXPIRATION_MS` | `86400000` |
| `ADMIN_EMAIL` | `<your admin email>` |
| `ADMIN_PASSWORD` | `<strong admin password>` |
| `FILE_STORAGE_TYPE` | `cloudinary` |
| `CLOUDINARY_URL` | `cloudinary://<api_key>:<api_secret>@<cloud_name>` |

*(Railway injects `PORT` automatically and `application-prod.yml` binds `server.port: ${PORT:8080}`.)*

### Step 3: Expose Public Domain & Wire GitHub Actions (Optional)
1. In the `educore-lms` service → **Settings → Networking → Generate Domain** to get your `https://<your-railway-service>.up.railway.app` URL.
2. In Railway **Project Settings → Tokens**, create a **Project Token**.
3. In GitHub → **Settings → Secrets and variables → Actions**:
   - **Secret:** `RAILWAY_TOKEN` = your Railway Project Token
   - **Variable:** `RAILWAY_APP_URL` = `https://<your-railway-service>.up.railway.app`
   - **Variable (optional):** `RAILWAY_SERVICE_NAME` = `educore-lms`
4. Every push to `main` now triggers [.github/workflows/deploy-secondary.yml](../.github/workflows/deploy-secondary.yml) after tests pass.

### Step 4: Verify
```bash
curl https://<your-railway-service>.up.railway.app/actuator/health
```
Expected response: `{"status":"UP"}`
