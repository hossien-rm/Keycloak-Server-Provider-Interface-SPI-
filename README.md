# Keycloak email domain authenticator

A small Java SPI that rejects browser logins when the user's email domain matches an administrator-configured domain. The demo blocks `block.com`. The domain is stored in Keycloak's authenticator configuration, not in the Java code.

## Requirements

- JDK 21 or newer, Maven 3.9+, and Docker Compose v2.
- Port 8080 available.

Keycloak is pinned to **26.8.2**, the latest stable release checked on November 30, 2026. The Maven dependencies and Docker image must use the same Keycloak version.

## Build and run

```sh
mvn clean verify
docker compose up -d
docker compose logs -f keycloak
```

Alternatively, use the included Maven wrapper: `./mvnw clean verify` on Linux/macOS or `.\mvnw.cmd clean verify` on Windows. The first build needs internet access to download dependencies.

The build creates `target/email-domain-authenticator.jar`. Compose mounts this file read-only at `/opt/keycloak/providers/email-domain-authenticator.jar`. Build before starting Docker; Compose intentionally fails if the JAR is missing. `start-dev` discovers the provider at startup. No Spring Boot application or executable/fat JAR is needed; Keycloak supplies the SPI dependencies.

Compose also imports `docker/email-domain-demo-realm.json` on first startup, including the browser flow, provider configuration, and two test users. Wait for the logs to report that Keycloak has started before testing.

This is a local development setup. The admin credentials and demo passwords are intentionally public. The server listens on localhost; use proper secrets, TLS, and a production database for deployment.

## Test in the browser

1. Open `http://localhost:8080/realms/email-domain-demo/account/` in a private browser window.
2. Sign in with one of these accounts. Both passwords are `Demo-password-123`.

| Username | Email | Expected result |
| --- | --- | --- |
| `blocked` | `blocked@block.com` | HTTP 403 error page: "Access with this email domain is not allowed." |
| `allowed` | `allowed@example.com` | Account console opens successfully |

Use a fresh private window or log out between accounts so an existing session does not select the previous user. Invalid passwords are still rejected by Keycloak before this provider runs.

## Change the domain in Admin Console

1. Open `http://localhost:8080/admin/` and sign in with `admin` / `admin`.
2. Select the **email-domain-demo** realm.
3. Go to **Authentication → Flows → browser-email-domain**.
4. On the **Email domain check** execution, open its configuration using the settings/action menu.
5. Edit **Blocked email domain** (for example, `example.com`) and save.
6. Start a new login. Now `allowed` is rejected and `blocked` can sign in. No rebuild or restart is required.

Enter a single domain without `@`, a URL, or a comma-separated list. Matching ignores case and surrounding whitespace, but is exact: blocking `block.com` does not block `sub.block.com` or `notblock.com`.

To test SSO, first sign in as `allowed`, change the blocked domain to `example.com`, then initiate another login in the same browser. The check also runs after the Cookie authenticator identifies the user. An already-issued token or already-open application session is not revoked by this provider.

## How the browser flow works

```text
browser-email-domain
├── identify-user                         REQUIRED
│   ├── Cookie                           ALTERNATIVE
│   └── login-form                       ALTERNATIVE
│       └── Username Password Form       REQUIRED
└── Email domain check                   REQUIRED
```

The user must be identified before reading their email. Grouping the cookie and form alternatives inside a required subflow ensures the final required domain check runs for both password and SSO logins. Do not put the check only inside the password form subflow, or mix it as a required execution beside top-level cookie alternatives.

For an existing realm, create a **Basic flow** with this structure under **Authentication → Flows**, add **Email domain check** using **Add execution**, configure the blocked domain, and bind the flow as the realm's **Browser flow**. Back up existing flows first and preserve any required MFA or identity-provider steps in your own identification subflow. The supplied demo intentionally uses only passwords and cookies.

## Implementation and error handling

- `EmailDomainAuthenticator` reads the identified `UserModel` and `AuthenticatorConfigModel` from `AuthenticationFlowContext`. Matching domains terminate authentication with an access-denied error and a readable HTTP 403 page; other domains call `context.success()`.
- A missing user or missing/blank domain configuration returns a readable error and denies login instead of silently bypassing the check. Users without an email pass because there is no matching domain; Keycloak remains responsible for email/profile validation.
- `EmailDomainAuthenticatorFactory` exposes the domain as a `ProviderConfigProperty`. Its stateless authenticator can be shared safely; no session or user data is cached. The `KeycloakSession` supplied by the factory is not retained; request data comes from the flow context.
- `META-INF/services/org.keycloak.authentication.AuthenticatorFactory` registers the factory for Keycloak discovery.
- Unexpected infrastructure exceptions propagate to Keycloak's normal error handling rather than being caught and treated as successful authentication.

This SPI covers the Browser flow. Direct Grant, service accounts, token refresh, and registration/profile updates are separate flows and are outside this exercise.

## Automated tests

```sh
mvn test
```

JUnit tests exercise blocked/allowed domains, exact and case-insensitive matching, missing email, live configuration changes, missing configuration/user errors, and SPI discovery. The browser steps above verify integration with a running server.

## Rebuild, stop, and reset

After changing Java code, run `docker compose stop keycloak`, `mvn clean verify`, then `docker compose up -d --force-recreate keycloak` to load the new JAR.

`docker compose down` stops the server and preserves its named data volume. Realm imports do not overwrite an existing realm, so editing the JSON will not change an already-imported realm.

For a clean demo, run `docker compose down -v` and then `docker compose up -d`. **This deletes all data in this Compose project's Keycloak volume.**

If the provider is missing from the console, check the startup logs and confirm the JAR was built before Compose started. If login reports a missing configuration, configure the required execution in the selected realm. If port 8080 is occupied, change the host port in Compose and use that port in browser URLs.

## Publish to GitHub

Create an empty GitHub repository, then run these commands from this directory (replace the remote URL):

```sh
git init
git add .
git commit -m "Add configurable Keycloak email domain authenticator"
git branch -M main
git remote add origin https://github.com/YOUR_USERNAME/email-domain-authenticator.git
git push -u origin main
```

`target/` and IDE files are ignored. Do not commit credentials for real environments.

## References

- Keycloak Server Developer Guide: `https://www.keycloak.org/docs/latest/server_development/` (Authenticator SPI and packaging).
- Keycloak container guide: `https://www.keycloak.org/server/containers` (provider directory and startup).
- Release used: `https://github.com/keycloak/keycloak/releases/tag/26.8.2`.
