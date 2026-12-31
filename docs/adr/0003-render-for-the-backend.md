# ADR 0003: Host the Spring Boot API on Render

- **Status:** Accepted
- **Date:** 2026-12-31

## Context

The [Spring Boot migration](../plans/2026-12-31-spring-boot-migration.md) adds a Java service that must run close to the Next.js functions (Frankfurt, `fra1`) and the Neon database (`eu-central-1`). The frontend stays on Vercel.

## Options

1. **Render, Free.** No cost, but a service stops after 15 minutes without traffic and is slow to start again.
2. **Render, 512 MB paid instance.** $7 a month when this was written, and always running.
3. **Another host.** Not compared in detail: the project owner already has a Render account, and Render meets the requirements below.

## Measurements

The image from this repository, run locally in Docker with a 512 MB limit. Render's own processors may give different times.

| CPU limit | Start | Memory after 1,500 requests |
|---|---|---|
| 0.5 | 18 s | 150 MB |
| 0.1 | 92 s | not measured |

Without the class data archive built into the image, the same starts took 24 s and 142 s.

## Decision

Use Render in its Frankfurt region, deployed from `backend/Dockerfile`. Use Free for development and staging. Move production to the paid instance before the live site depends on the API (step 4 of the plan).

## Consequences

- Render has a Frankfurt region, HTTPS, environment variables for secrets and HTTP health checks, and builds Java from a Dockerfile.
- Use `/actuator/health/liveness` as Render's health check. It does not touch the database, so a database outage does not restart the service, and the checks do not keep Neon awake.
- Memory is not a concern now. Measure again after adding Spring Security and the API.
- Measure the real start time on Render before the live site uses the service.
