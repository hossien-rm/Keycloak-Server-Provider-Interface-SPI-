# Keycloak email domain authenticator

A small Java SPI that rejects browser logins when the user's email domain matches an administrator-configured domain. The demo blocks `block.com`. The domain is stored in Keycloak's authenticator configuration, not in the Java code.

Keycloak includes a range of different authentication mechanisms: kerberos, password, otp and others. These mechanisms may not meet all of your requirements and you may want to plug in your own custom ones. Keycloak provides an authentication SPI that you can use to write new plugins. The Admin Console supports applying, ordering, and configuring these new mechanisms.

## Requirements

- JDK 21 or newer, Maven 4
- Keycloak is version to **26.8.2**
- Port 8080 available.

## Build and run

```sh
mvn clean verify
docker compose up -d
docker compose logs -f keycloak
```

The build creates `target/email-domain-authenticator.jar`. Compose mounts this file read-only at `/opt/keycloak/providers/email-domain-authenticator.jar`. Build before starting Docker; Compose intentionally fails if the JAR is missing. `start-dev` discovers the provider at startup. No Spring Boot application or executable/fat JAR is needed; Keycloak supplies the SPI dependencies.

Compose also imports `docker/email-domain-demo-realm.json` on first startup, including the browser flow, provider configuration, and two test users. Wait for the logs to report that Keycloak has started before testing.


## Test in the browser

1. Open `http://localhost:8080/realms/email-domain-demo/account/` in a browser.
2. Sign in with one of these accounts. Both passwords are `123`.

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


## Implementation and error handling

- `EmailDomainAuthenticator` reads the identified `UserModel` and `AuthenticatorConfigModel` from `AuthenticationFlowContext`. Matching domains terminate authentication with an access-denied error and a readable HTTP 403 page; other domains call `context.success()`.
- A missing user or missing/blank domain configuration returns a readable error and denies login instead of silently bypassing the check. Users without an email pass because there is no matching domain; Keycloak remains responsible for email/profile validation.
- `EmailDomainAuthenticatorFactory` exposes the domain as a `ProviderConfigProperty`. Its stateless authenticator can be shared safely; no session or user data is cached. The `KeycloakSession` supplied by the factory is not retained; request data comes from the flow context.
- `META-INF/services/org.keycloak.authentication.AuthenticatorFactory` registers the factory for Keycloak discovery.

## Rebuild, stop, and reset

After changing Java code, run `docker compose stop keycloak`, `mvn clean verify`, then `docker compose up -d --force-recreate keycloak` to load the new JAR.

`docker compose down` stops the server and preserves its named data volume. Realm imports do not overwrite an existing realm, so editing the JSON will not change an already-imported realm.

For a clean demo, run `docker compose down -v` and then `docker compose up -d`. **This deletes all data in this Compose project's Keycloak volume.**

If Docker reports `bind source path does not exist` for the provider JAR, run `mvn package` and then `docker compose up -d --force-recreate keycloak`. Docker needs the host JAR on every startup. `mvn clean` removes it, use `mvn package` to recreate it.

If the provider is missing from the console, check the startup logs and confirm the JAR was built before Compose started. If login reports a missing configuration, configure the required execution in the selected realm. If port 8080 is occupied, change the host port in Compose and use that port in browser URLs.


## References

- Keycloak Server Developer Guide: `https://www.keycloak.org/docs/latest/server_development/` (Authenticator SPI and packaging).
- Keycloak container guide: `https://www.keycloak.org/server/containers` (provider directory and startup).
- Sample SPI: `https://github.com/DanieleSalvalaglio/Keycloak-custom-auth-spi` (Example of SPI in github).


