# Orders API

[![CI](https://github.com/amarillaRodrigo/spring-boot-orders-api/actions/workflows/ci.yml/badge.svg)](https://github.com/amarillaRodrigo/spring-boot-orders-api/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.5-6DB33F?logo=spring&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-316192?logo=postgresql&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue)

A small but complete e-commerce backend: **customers, products and orders**, with JWT
authentication, role-based access control, a versioned database schema and an end-to-end test suite
that runs against real PostgreSQL.

It is the reference implementation I reach for when a client asks *"how do you build a Spring Boot
service?"* — every decision below is one I have had to defend in production.

---

## What is inside

- **Spring Boot 3.5 / Java 21**, layered by feature (`auth`, `user`, `product`, `order`).
- **Stateless JWT authentication** — HS256 access tokens (15 min) plus opaque refresh tokens (7 days)
  stored as SHA-256 hashes, with rotation on every refresh.
- **Role-based access control** — `CUSTOMER` and `ADMIN`, enforced with `@PreAuthorize`.
- **PostgreSQL 16 + Flyway** — the migration owns the schema; Hibernate runs with
  `ddl-auto: validate`, so a drifted entity fails at startup instead of corrupting data.
- **Validation and RFC 9457 errors** — every failure is `application/problem+json` with a stable
  machine-readable `code`.
- **Tests** — unit tests with Mockito, MVC slice tests with `@WebMvcTest`, and a full-stack test
  against a **Testcontainers** PostgreSQL instance.
- **Docker** — multi-stage image running as a non-root user, plus a `docker-compose` stack.
- **OpenAPI 3** — interactive docs at `/swagger-ui.html`.

## Architecture

```mermaid
flowchart LR
    client[Client] -->|HTTPS + Bearer JWT| api[Spring Boot API]
    api --> sec[Spring Security<br/>JWT resource server]
    api --> svc[Services<br/>@Transactional]
    svc --> jpa[Spring Data JPA]
    jpa --> pg[(PostgreSQL 16)]
    flyway[Flyway migrations] --> pg
    api --> docs[OpenAPI / Swagger UI]
```

Request flow for a protected endpoint:

1. `BearerTokenAuthenticationFilter` validates the signature, issuer and expiry of the JWT.
2. The `roles` claim becomes `ROLE_CUSTOMER` / `ROLE_ADMIN` authorities.
3. `@PreAuthorize` and the controller's ownership checks decide what the caller may see.
4. The service runs inside a transaction and returns a DTO — entities never leave the boundary.

## Quick start

### Docker Compose

```bash
git clone https://github.com/amarillaRodrigo/spring-boot-orders-api.git
cd spring-boot-orders-api
docker compose up --build
```

The API is on `http://localhost:8080`, Swagger UI on
`http://localhost:8080/swagger-ui.html`. Compose starts PostgreSQL, waits for its healthcheck, then
starts the API and creates a bootstrap admin (`admin@orders.local` / `AdminPassword123!` — local
demo only).

### Local JVM

```bash
# 1. PostgreSQL (any instance works, or just the database from compose)
docker compose up -d db

# 2. A real secret: the application refuses to start without one
export JWT_SECRET="$(openssl rand -base64 48)"
export APP_ADMIN_EMAIL="admin@orders.local"
export APP_ADMIN_PASSWORD="AdminPassword123!"

# 3. Run
./mvnw spring-boot:run        # or: mvn spring-boot:run
```

`JWT_SECRET` must be at least 32 bytes. There is no default on purpose: a placeholder secret that
silently works in development is how it ends up in production.

## API

| Method | Path | Access | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/register` | public | Create a customer and return a token pair |
| `POST` | `/api/v1/auth/login` | public | Exchange email + password for a token pair |
| `POST` | `/api/v1/auth/refresh` | refresh token | Rotate the refresh token and issue a new pair |
| `POST` | `/api/v1/auth/logout` | refresh token | Revoke a refresh token |
| `GET` | `/api/v1/products` | authenticated | List active products (paginated) |
| `GET` | `/api/v1/products/{id}` | authenticated | Product detail |
| `POST` | `/api/v1/products` | `ADMIN` | Create a product |
| `PATCH` | `/api/v1/products/{id}/deactivate` | `ADMIN` | Soft-delete a product |
| `POST` | `/api/v1/orders` | authenticated | Place an order for the caller |
| `GET` | `/api/v1/orders` | authenticated | Own orders; all orders for admins |
| `GET` | `/api/v1/orders/{id}` | authenticated | Own order; any order for admins |
| `PATCH` | `/api/v1/orders/{id}/status` | `ADMIN` | Move the order through its lifecycle |

Health check: `GET /actuator/health`.

### End-to-end example

```bash
API=http://localhost:8080

# Register a customer
TOKENS=$(curl -s -X POST $API/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"AnaPassword123!"}')
CUSTOMER=$(echo "$TOKENS" | jq -r .accessToken)

# Log in as the bootstrap admin
ADMIN=$(curl -s -X POST $API/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@orders.local","password":"AdminPassword123!"}' | jq -r .accessToken)

# Create a product (admin only)
PRODUCT=$(curl -s -X POST $API/api/v1/products \
  -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d '{"sku":"KB-001","name":"Mechanical keyboard","price":120.00}' | jq -r .id)

# Place an order (customer)
ORDER=$(curl -s -X POST $API/api/v1/orders \
  -H "Authorization: Bearer $CUSTOMER" -H 'Content-Type: application/json' \
  -d "{\"items\":[{\"productId\":\"$PRODUCT\",\"quantity\":3}]}" | jq -r .id)

# Confirm it (admin)
curl -s -X PATCH $API/api/v1/orders/$ORDER/status \
  -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' \
  -d '{"status":"CONFIRMED"}' | jq
```

Errors look like this:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "An order in state CONFIRMED cannot move to DELIVERED",
  "code": "invalid_order_state",
  "timestamp": "2026-12-06T03:12:44.512Z"
}
```

## Design decisions

**Refresh tokens are opaque and hashed, not JWTs.** A JWT cannot be revoked without a denylist, so a
logout would be a lie. Here the refresh token is a random 256-bit value; the database stores only its
SHA-256 hash, and every refresh revokes the presented token. A leaked database does not hand out
sessions.

**The order stores the unit price at purchase time.** Changing a product's price later never rewrites
history. `order_item.unit_price` is the source of truth for what the customer actually agreed to.

**The status machine is explicit.** `PENDING → CONFIRMED → SHIPPED → DELIVERED`, with cancellation
allowed before shipping. Illegal transitions return `409 invalid_order_state` instead of silently
accepting a nonsense state.

**Flyway owns the schema.** `ddl-auto: validate` means a missing migration breaks the startup, which
is exactly when you want to find out — not at 3 a.m. when Hibernate decides to alter a column.

**Money is `NUMERIC(12,2)`, not `double`.** BigDecimal in the entity, exact decimals in PostgreSQL,
no rounding surprises in totals.

**Lists never load line items.** `GET /orders` returns a summary projection; the detail endpoint
fetches items and products in a single query. This is the difference between 1 query and 21 on a
20-row page.

**Optimistic locking on orders.** A `@Version` column makes two concurrent status updates collide
instead of overwriting each other.

**Errors are machine-readable.** Clients branch on `code`, never on the message text. Validation
errors include a field map.

**The app fails fast on a weak JWT secret.** Missing or short secret → startup error with the exact
command to generate one.

## Tests

```bash
mvn verify
```

| Suite | What it proves |
| --- | --- |
| `OrderStatusTest` | Every allowed and forbidden transition |
| `AuthServiceTest` | Email normalisation, duplicate registration, credential errors, refresh rotation and reuse rejection |
| `OrderServiceTest` | Total calculation, inactive products, ownership checks, invalid transitions |
| `JwtServiceTest` | Token subject, roles, issuer, expiry and secret validation |
| `OrderControllerTest` | HTTP contract, validation errors and `403` on admin-only routes |
| `OrdersApiE2ETest` | Flyway migration, schema validation, full customer + admin flow against PostgreSQL |

The end-to-end suite uses Testcontainers and is skipped automatically when Docker is not available.
CI runs it on every push.

## Configuration

| Variable | Default | Notes |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/orders` | JDBC URL |
| `DB_USER` / `DB_PASSWORD` | `orders` / `orders` | Credentials |
| `JWT_SECRET` | — | **Required**, at least 32 bytes |
| `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD` | — | Optional bootstrap admin |
| `PORT` | `8080` | HTTP port |

## Project layout

```
src/main/java/dev/rodrigoamarilla/orders
├── auth/       registration, login, refresh, logout, refresh-token entity
├── user/       user entity, roles, repository
├── product/    product catalogue (soft delete)
├── order/      order aggregate, status machine, order endpoints
├── security/   JWT issuing and configuration properties
├── config/     security filter chain, OpenAPI, admin bootstrap
└── common/     problem+json handler, pagination envelope, domain exceptions

src/main/resources/db/migration   Flyway migrations
src/test/java                     unit, slice and end-to-end tests
```

## Known limitations

Being explicit about what this is *not* saves everyone time:

- No rate limiting on `/auth/login` (a production deployment needs it, plus account lockout).
- No email verification or password reset flow.
- Refresh-token reuse is rejected per token, but there is no "revoke every session" endpoint.
- Single service, no message broker: fine for the domain, not a microservices template.
- No tracing/metrics export yet — only Actuator health and info.

## License

MIT — see [LICENSE](LICENSE).
