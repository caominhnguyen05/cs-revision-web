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

Use Render in its Frankfurt region, deployed from `backend/Dockerfile`. Use Free for now, including for the live site.

The first version of this decision was to pay before the live site depended on the API. It changed on 2027-01-02: this is a personal project with few users, so the cost is not justified yet. Move to the paid instance when regular users notice the delay.

## Consequences

- After 15 minutes without traffic, the next request has to start the API, which takes longer than the 10 seconds the site waits. A signed-in student then sees an error page with a retry button, and it works once the API has started. Papers that Vercel has already cached still show to signed-out visitors.
- Render has a Frankfurt region, HTTPS, environment variables for secrets and HTTP health checks, and builds Java from a Dockerfile.
- Use `/actuator/health/liveness` as Render's health check. It does not touch the database, so a database outage does not restart the service, and the checks do not keep Neon awake.
- Memory is not a concern now. Measure again after adding Spring Security and the API.
- The real start time on Render has not been measured.
