# Gotchas

Rationale for the shortcuts this skill exists to prevent. Read before deviating.

| Excuse                                                   | Reality                                                                                                                                                                     |
| -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| "Ask whether it's oauth2 or jwt."                        | The repo fixes oauth2 with Keycloak; there is nothing to choose.                                                                                                            |
| "A UI means a new Gateway."                              | A microservice carries its own React webapp as a federation remote; generate a Gateway only when explicitly requested.                                                      |
| "Add the app to `reactive-mf.jdl`."                      | That file records the original scaffold. Create `<baseName>.jdl` and generate from it.                                                                                      |
| "Run `jhipster jdl <baseName>.jdl` from the repo root."  | The destination root is the JDL's directory, so a root-level JDL scaffolds over the monorepo. Run it inside `<baseName>/`.                                                  |
| "Ship the generator's `@module-federation/vite` pin."    | A divergent copy breaks shared React and the app never mounts. Set it to the root `overrides` value, install from the root, and `npm run verify:deps` must print `DEPS_OK`. |
| "The `An error has occurred :-(` page is the error."     | It is a 4-second timer in `index.html`; read the browser console and Vite log for the real failure.                                                                         |
| "The generated settings menu will render."               | FontAwesome draws no `<svg>` for an unregistered icon. Register `faCog`, `faMoon`, `faSun`, `faCircleHalfStroke` in `app/config/icon-loader.ts` and assert them.            |
| "`AGENTS.md` can come later."                            | It is a convergence item, together with the root README and "Where rules live".                                                                                             |
| "Swagger/federation/branding/catalog/k8s are polish."    | They define done; a service missing them is not integrated.                                                                                                                 |
| "Pick a port that seems free."                           | Derive the next free pair from existing apps and confirm with `Get-NetTCPConnection -LocalPort <port> -State Listen`.                                                       |
| "Reuse the datastore host port an earlier service uses." | Take the next free host port, publish only the host side, and update every `localhost` URL; container and cluster ports keep the store default.                             |
| "Liquibase doesn't apply to microservices."              | It applies whenever the service uses SQL; non-SQL stores keep their own migration story.                                                                                    |
| "Offer only the three stores already in use."            | The generator offers `sql`, `mongodb`, `couchbase`, `cassandra`, `neo4j` and `no`, plus the SQL sub-choices; repo precedent is a recommendation only.                       |
