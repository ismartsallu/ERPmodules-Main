# ERP System

Full-stack Enterprise Resource Planning (ERP) platform built with **Java 21**, **Spring Boot 3.4**, **MySQL 8**, and **React 19** (Vite + Tailwind CSS v4).

## Architecture

```text
spring-react/
├── backend/                  # Spring Boot 3 modular monolith (Java 21 + MySQL 8 + Flyway)
│   ├── src/main/java/com/erp/api/
│   │   ├── modules/          # 17 domain modules (GL, AP, AR, CM, OM, PO, INV, HR, Payroll, ZATCA, ...)
│   │   ├── security/         # JWT + TOTP MFA + scoped RBAC
│   │   └── shared/           # Exception mapping, AES-256-GCM field encryption, auditing
│   ├── src/main/resources/   # application.yml, application-dev.yml, application-prod.yml, db/migration/
│   └── Dockerfile
├── frontend/                 # React 19 SPA (feature-driven architecture + Nginx reverse proxy)
│   ├── src/
│   │   ├── app/              # App shell and route registration
│   │   ├── components/       # UI kit, layout shell, shared ERP components
│   │   ├── features/         # Vertical feature slices matching backend domains
│   │   └── lib/              # HTTP client, auth store, formatting utilities
│   ├── nginx.conf
│   └── Dockerfile
├── docker-compose.yml        # Production container stack (MySQL 8.4 + Spring Boot + Nginx)
├── docker-compose.dev.yml    # Local MySQL 8.4 container for IDE development
└── .env.example              # Required environment variables template
```

## Quick Start (Docker Production Stack)

1. Configure environment secrets:

```bash
cp .env.example .env
# Set strong values in .env for DB_PASSWORD, DB_ROOT_PASSWORD, JWT_SECRET, FIELD_ENCRYPTION_KEY, SEED_ADMIN_PASSWORD
```

2. Build and start MySQL, the API, and Nginx:

```bash
docker compose --env-file .env up -d --build
```

3. Open `http://localhost` (or `http://localhost:${FRONTEND_PORT}`). Health checks are available at `/health` and `/actuator/health`.

## Local Development

1. Start MySQL 8.4:

```bash
docker compose -f docker-compose.dev.yml up -d
```

2. Run the backend (starts with `dev` profile on port `5002`, demo data enabled):

```bash
cd backend
./mvnw spring-boot:run
```

3. Run the frontend (starts Vite on port `5173`, proxying `/api` to `localhost:5002`):

```bash
cd frontend
npm install
npm run dev
```

## Tests & Verification

```bash
# Backend integration tests
cd backend && ./mvnw test

# Frontend unit & component tests + production bundle
cd frontend && npm test -- --run && npm run build
```
