# JHipster generated Docker-Compose configuration

## Usage

Start the gateway, Consul and the consul config loader only:

```powershell
npm run docker-compose
```

Add named services after `--`; the gateway, Consul and `consul-config-loader` are always included,
and each app brings its own database and Keycloak through Compose `depends_on`:

```powershell
npm run docker-compose -- mfg blog payments
```

Valid names are `gateway`, `mfg`, `blog`, `store`, `orders` and `payments`; comma-separated values
such as `npm run docker-compose -- mfg,blog` also work. Start the full stack (all six apps) with:

```powershell
npm run docker-compose -- blog store orders payments mfg
```

Stop the stack with `npm run docker-compose:down`. The script runs
`docker compose -f docker-compose/docker-compose.yml up --wait <services>` from the repo root, so
`docker compose -f docker-compose/docker-compose.yml up -d` remains the equivalent for the full
stack.

## Before you start

Each checkout (the main checkout or a worktree) must use its own Compose project name, or stacks
share containers and volumes. From this directory, copy the example file and set a unique name:

```powershell
Copy-Item .env.example .env
# then edit .env, e.g. COMPOSE_PROJECT_NAME=myportfolio-fix-docker-compose-runtime
```

Compose loads this directory's `.env` automatically (it is the project directory), and fails with a
clear message when the variable is unset or empty. Running from the repo root with
`docker compose -f docker-compose/docker-compose.yml ...` loads the same file. A shell-set
`COMPOSE_PROJECT_NAME` overrides the file. Named volumes are prefixed with the project name, so a
new name starts with empty volumes and Keycloak re-imports the realm from `./realm-config`.

The first start on empty volumes takes 2-3 minutes: Keycloak builds its Quarkus app and imports the
realm before its management port answers. The Keycloak healthcheck allows 180s of start-up
(`start_period`) plus its usual 20 x 5s of retries, so dependent services wait instead of aborting
the run. The flip side: a genuinely broken Keycloak (including the Dev Drive missing-script case
below) only reports unhealthy after about 4m40s.

## Keycloak data persistence

Keycloak runs with `KC_DB=dev-file` (an H2 database under `/opt/keycloak/data`). A named volume
`keycloak-data` is mounted at `/opt/keycloak/data` in every Keycloak compose file
(`docker-compose/docker-compose.yml`, `gateway/src/main/docker/keycloak.yml`,
`blog/src/main/docker/keycloak.yml`, `store/src/main/docker/keycloak.yml`), so users survive both
restarts and container recreation. Before this change, recreating the container wiped them.

- Compose prefixes volume names with the project name set in the compose directory's `.env`:
  `<project>_keycloak-data` for this stack (e.g. `myportfolio-main_keycloak-data`),
  `gateway_keycloak-data` (gateway stack), `blog_keycloak-data` and `store_keycloak-data`
  (per-app stacks). All stacks publish host ports 9080/9443, so run one at a time.
- Realm JSON in `./realm-config` is only imported when the realm does not already exist. After
  editing the realm config, remove the volume to force a re-import.
- `docker:keycloak:down` keeps the data; `docker:keycloak:reset` (`down -v`) wipes it.
  `ci:e2e:teardown` and any other `down -v` also wipe it (e2e intentionally starts clean).
- Adopting this change on an existing environment: users created since the last Keycloak container
  creation exist only in that old container's writable layer and are lost once. Export them or ask
  users to re-register before recreating the container; the data volume prevents this going forward.
- After bumping the Keycloak image, remove the volume so a fresh H2 database is created. H2 file
  compatibility across Keycloak versions is not guaranteed.

## Windows Dev Drive (ReFS) required fix

If this repository is checked out on a **Windows Dev Drive** (an ReFS volume, e.g. `V:`), Docker
Desktop's file sharing cannot see files on it: bind mounts appear **empty** (a file mount shows up as
a phantom empty directory instead). This breaks the Keycloak realm import in `docker-compose.yml`
— Keycloak logs `Import finished successfully` but imports nothing, and the apps then fail to start
with `Unable to resolve Configuration with the provided Issuer of ".../realms/jhipster"` (`Realm does
not exist`). Keycloak also reports `unhealthy` because its healthcheck script is not visible either.

Fix: allow the two filesystem filter drivers Docker needs on the Dev Drive (they are detached by
default on Dev Drives). Run in an **elevated** PowerShell:

```powershell
fsutil devdrv setfiltersallowed /f /volume <DRIVE> "bindFlt, wcifs"
```

Then restart the file-sharing stack (no reboot required):

```powershell
wsl --shutdown
```

and restart Docker Desktop. Finally **recreate** the containers so they pick up working mounts
(placeholders created while the filters were disabled persist in the container):

```powershell
docker compose -f docker-compose/docker-compose.yml down
docker compose -f docker-compose/docker-compose.yml up -d
```

Verify before starting the apps:

```powershell
docker run --rm -v "<REPO>/gateway/src/main/docker/realm-config:/test" alpine ls -la /test
```

`jhipster-realm.json` must appear in the listing.

References: [docker/for-win#13719](https://github.com/docker/for-win/issues/13719) and
[Microsoft Dev Drive docs — filters for common scenarios](https://learn.microsoft.com/en-us/windows/dev-drive/#filters-for-common-scenarios).
A drive-letter mapping (e.g. `V:`) is required — Dev Drives mounted at a directory path are not
supported by this workaround.

Because Keycloak data is now persistent, a realm import that still fails after fixing the mounts
needs a forced clean import: `npm run docker:keycloak:reset --workspace gateway` (or remove the
volume).

## Configured Docker services

### Service registry and configuration server:

- [Consul](http://localhost:8500)

### Applications and dependencies:

The gateway is the main entry point and publishes host port 8080. Each microservice's port is also
published on the host (blog 8081, store 8082, orders 8083, payments 8084, mfg 8085) so it can be opened
directly in a browser. Inside the compose network they are still normally reached through the
gateway: the microfrontend routes below and the API proxy at `/services/<name>/...`. Direct access
bypasses the gateway's token handling, so protected `/api/**` calls return `401` without a bearer
token. Direct browser visits to 8081-8085 now `302`-redirect to the corresponding gateway route
(for example, localhost:8084 redirects to http://localhost:8080/payments). The redirect is
landing-only: any document request (`Accept: text/html`) is answered with a `302` to
`http://localhost:8080/<service>`, so the requested path is not carried over. A visit to
`http://localhost:8081/blog/post/5` therefore lands on the blog landing page, not on that post; the
gateway remains the entry point for deep links.

- [gateway](http://localhost:8080) (gateway application)
- gateway's postgresql database
- [blog](http://localhost:8081) (microservice application, served by the gateway at http://localhost:8080/blog)
- blog's neo4j database
- [store](http://localhost:8082) (microservice application, served by the gateway at http://localhost:8080/store)
- store's mongodb database
- [orders](http://localhost:8083) (microservice application, served by the gateway at http://localhost:8080/orders)
- orders's postgresql database
- [payments](http://localhost:8084) (microservice application, served by the gateway at http://localhost:8080/payments)
- payments's postgresql database
- [mfg](http://localhost:8085) (microservice application, served by the gateway at http://localhost:8080/mfg)
- mfg's postgis database

### Additional Services:

- [Keycloak server](http://localhost:9080)

### Login redirects and the Keycloak host name

The gateway no longer overrides `SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_OIDC_AUTHORIZATION_URI`.
Keycloak runs without `KC_HOSTNAME`, so it advertises the host it was reached with: discovery over
the compose network returns `http://keycloak:9080/...` for the browser-facing authorization
endpoint. The browser must therefore be able to resolve `keycloak:9080`, for example with a hosts
file entry such as `127.0.0.1 keycloak`; without it the login redirect cannot complete. Issuer,
token and JWKS discovery remain on the internal `keycloak` name — the trade-off is that
interactive login needs that hosts-file entry, and an environment whose browser cannot resolve
`keycloak` must override the authorization URI again.
