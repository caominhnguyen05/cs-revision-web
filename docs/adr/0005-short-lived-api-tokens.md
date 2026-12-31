# ADR 0005: Identify users to the API with short-lived signed tokens

- **Status:** Accepted
- **Date:** 2026-12-31

## Context

Better Auth in the Next.js app owns accounts and sessions. The Spring Boot API needs to know which user a request is for, without trusting a user ID that a caller could make up.

## Options

1. **The API looks up the session cookie in the database.** Sign-out takes effect at once, but the API would depend on Better Auth's tables and cookie format.
2. **A shared secret between the two servers.** Simple, but anyone who has the secret can act as any user.
3. **Signed tokens (JWT).** The Next.js server signs a token with a private key, and the API checks it with the public key. The API needs no secret.

## Decision

Option 3, with the Better Auth JWT plugin and Spring Security.

- The token holds the user ID, issuer, audience and times, and nothing else. It is valid for five minutes.
- It is signed with ES256, which both libraries support. The API accepts no other algorithm.
- The Next.js server sends the token to the API. The browser never receives one.
- Signing keys are in the `jwks` table, encrypted with `BETTER_AUTH_SECRET`. The public keys are at `/api/auth/jwks`.

## Consequences

- After sign-out no new token can be created, but one that already exists works until it expires. Spring also allows 60 seconds of clock difference.
- If the API cannot fetch the public keys, it answers 500 rather than 401, because the caller's token may be valid.
- Changing `BETTER_AUTH_SECRET` makes the stored private keys unreadable. Delete the rows in `jwks` at the same time, and new keys are created.
