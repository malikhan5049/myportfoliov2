# myportfoliov2

A JHipster 9 reactive microservices monorepo managed with npm workspaces. It contains a gateway with a React microfrontend shell and four backend microservices, all built with Spring WebFlux and Gradle.

## Architecture

| App        | Kind                          | HTTP port | Webapp dev port | Database             | Entities                                  |
| ---------- | ----------------------------- | --------- | --------------- | -------------------- | ----------------------------------------- |
| `gateway`  | Gateway + microfrontend shell | 8080      | 9000            | PostgreSQL           | —                                         |
| `blog`     | Microservice                  | 8081      | 9001            | Neo4j                | Blog, Post, Tag                           |
| `store`    | Microservice                  | 8082      | 9002            | MongoDB              | Product                                   |
| `orders`   | Microservice                  | 8083      | 9003            | PostgreSQL           | Order                                     |
| `payments` | Microservice                  | 8084      | 9004            | PostgreSQL           | Payment                                   |
| `mfg`      | Microservice                  | 8085      | 9005            | PostgreSQL + PostGIS | CardProduct, Offer, Merchant, Branch, +11 |

**Core infrastructure** (Docker Compose): Consul (`8500`, also `8300`/`8600`), Keycloak (`9080` HTTP, `9443` HTTPS, admin console credentials `admin`/`admin` in local dev), and per-app databases.

Service discovery uses Consul. Authentication uses OAuth2/OpenID Connect via Keycloak (realm `jhipster`).

## Prerequisites

- **Node.js** >= 24.21.0 and **npm** (npm workspaces; run npm commands from the repo root).
- **Java** (for Spring Boot/Gradle builds).
- **Gradle Wrapper** bundled with each app (`gradlew` / `gradlew.bat`) — do not use a system Gradle installation.
- **Docker** and Docker Compose — required for local infrastructure, app containers, and integration tests that use Testcontainers.
- **Git**.

## Setting up development environment

1. **Clone and install dependencies** (from the repository root):

   ```bash
   npm install
   ```

2. **Start local infrastructure**. The easiest path is the provided Docker Compose stack, which starts Consul, Keycloak, databases, and the app containers:

   ```bash
   npm run docker-compose
   ```

   To stop it:

   ```bash
   npm run docker-compose:down
   ```

   If you prefer running app processes locally, start the infrastructure services you need (at minimum Consul and Keycloak, plus the database for the app you are working on). You can start a single app database with:

   ```bash
   npm run docker:db:up --workspace gateway
   npm run docker:db:up --workspace blog
   npm run docker:db:up --workspace store
   npm run docker:db:up --workspace orders
   ```

3. **Run the applications in development mode**. From the repo root, start all apps:

   ```bash
   npm run watch
   ```

   Or run a specific app:

   ```bash
   npm run watch --workspace gateway
   npm run watch --workspace blog
   npm run watch --workspace store
   npm run watch --workspace orders
   ```

4. **Access the local apps**:

   - Gateway: http://localhost:8080 (app) / http://localhost:9000 (webapp dev server, when applicable)
   - Blog: http://localhost:8081 / http://localhost:9001
   - Store: http://localhost:8082 / http://localhost:9002
   - Orders: http://localhost:8083 / http://localhost:9003
   - Consul UI: http://localhost:8500
   - Keycloak: http://localhost:9080

5. **Windows / Dev Drive note**: if the repository lives on a Windows Dev Drive (ReFS), Docker bind mounts may appear empty unless the appropriate Dev Drive/virtiofs filter settings are enabled. See [docker-compose/README-DOCKER-COMPOSE.md](docker-compose/README-DOCKER-COMPOSE.md) for details.

## Common commands

Run these from the repository root:

| Command                                              | Description                                               |
| ---------------------------------------------------- | --------------------------------------------------------- |
| `npm run watch`                                      | Start dev/watch for all apps.                             |
| `npm run build`                                      | Build all apps.                                           |
| `npm run webapp:test`                                | Run frontend tests across workspaces (Vitest).            |
| `npm run webapp:test --workspace <app>`              | Run frontend tests for one app.                           |
| `npm run ci:backend:test --workspaces --if-present`  | Run backend tests across workspaces.                      |
| `npm run ci:frontend:test --workspaces --if-present` | Run frontend tests across workspaces.                     |
| `npm run prettier:check`                             | Check formatting.                                         |
| `npm run prettier:format`                            | Format files with Prettier.                               |
| `npm run docker-compose`                             | Start the full Docker Compose stack.                      |
| `npm run docker-compose:down`                        | Stop the Docker Compose stack.                            |
| `npm run java:docker`                                | Build Jib container images for all apps.                  |
| `npm run ci:e2e:prepare`                             | Prepare e2e environment (starts compose stack).           |
| `npm run ci:e2e:run`                                 | Run Cypress e2e tests across workspaces.                  |
| `npm run ci:e2e:teardown`                            | Tear down e2e environment (`docker compose ... down -v`). |

## Project structure

```text
.
├── blog/                  # Blog microservice (Neo4j, WebFlux)
├── gateway/               # Gateway + React microfrontend shell (PostgreSQL, WebFlux)
├── store/                 # Store microservice (MongoDB, WebFlux)
├── docker-compose/        # Local Docker Compose stack and infra config
├── kubernetes/            # Kubernetes manifests (kustomize/skaffold)
├── docs/                  # Project docs and superpowers artifacts
├── package.json           # npm workspaces and root scripts
└── reactive-mf.jdl        # Original scaffold reference (do not regenerate from it)
```

## Documentation

- App READMEs: [gateway/README.md](gateway/README.md), [blog/README.md](blog/README.md), [store/README.md](store/README.md)
- Docker Compose: [docker-compose/README-DOCKER-COMPOSE.md](docker-compose/README-DOCKER-COMPOSE.md)
- Kubernetes: [kubernetes/K8S-README.md](kubernetes/K8S-README.md)
- Agent guidance: [AGENTS.md](AGENTS.md)

> `reactive-mf.jdl` and each app's `.yo-rc.json` are scaffold references. Do not regenerate apps from the JDL; add entities with the JHipster entity sub-generator as described in [AGENTS.md](AGENTS.md).
