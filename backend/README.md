# ERP Backend API

Java 21 + Spring Boot 3.4 modular monolith backed by MySQL 8, Flyway migrations, Spring Security (JWT + TOTP MFA), and Apache POI / OpenPDF / ZXing / BouncyCastle / Santuario.

## Profiles

- `dev` (default locally): Port `5002`, JPA `ddl-auto: update`, Swagger UI enabled (`/swagger-ui.html`), demo seeding enabled (`DEMO_SEED=true`), local CORS origins allowed.
- `prod`: Port `8080`, graceful shutdown, Flyway enabled + Hibernate `ddl-auto: validate`, Swagger disabled, strict startup validation for `JWT_SECRET` and `FIELD_ENCRYPTION_KEY`.

## Commands

```bash
./mvnw test               # Run integration test suite (H2 in MySQL compatibility mode)
./mvnw clean package      # Build executable fat JAR at target/erp-backend.jar
./mvnw spring-boot:run    # Run locally with dev profile
```
