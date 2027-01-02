# Deployment

| Part | Host | Deploys when |
|---|---|---|
| Site (`frontend/`) | Vercel | `main` changes |
| API (`backend/`) | Render, from [render.yaml](../render.yaml) | `backend/` changes on `main` and its checks pass |
| Database | Neon | Someone runs a [migration](database-migrations.md) |

Migrate first, then run [api-role.sql](../backend/database/api-role.sql) if it changed, then merge the API (merging deploys it), then the site.

## Set up the API

Do this once. The owner of the accounts runs it. Keep the password in a password manager only.

### 1. Create the database role

The API uses its own role, which can only read papers and the IDs and names of accounts, change progress, attempts and classrooms, and save a role once. In the Neon SQL Editor, choose the production branch and database, and run this with a long random password:

```sql
CREATE ROLE cs_revision_api LOGIN PASSWORD 'PASSWORD';
```

Create the role with SQL, not on Neon's Roles page: a role from that page can do almost everything. Then run the contents of [api-role.sql](../backend/database/api-role.sql) in the same place. Run it again after a migration whenever the file has changed: it is safe to repeat.

### 2. Create the service

1. In Vercel, check that `BETTER_AUTH_URL` for production is exactly the `AUTH_URL` in `render.yaml`, with no slash at the end. Otherwise the API refuses every token.
2. In Render, choose **New > Blueprint** and connect this repository. Render reads `render.yaml` from `main`.
3. Enter the two values it asks for. Use Neon's direct host, without `-pooler`:
   - `SPRING_DATASOURCE_URL`: `jdbc:postgresql://HOST/DATABASE?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory`
   - `SPRING_DATASOURCE_PASSWORD`: the password from step 1

### 3. Check it

With `API` as the service's address:

```bash
curl -i $API/actuator/health/readiness             # 200: it can use the database
curl -i "$API/api/v1/papers?program=igcse"         # 200: the papers
curl -i $API/api/v1/me/progress                    # 401: a token is required
```

### 4. Connect the site

1. Open the readiness address above and wait until it answers. The free plan sleeps when idle ([ADR 0003](adr/0003-render-for-the-backend.md)); to change it, edit `plan` in `render.yaml`, not in the dashboard.
2. In Vercel, set `SPRING_API_URL` to the service's address for **Production**, then deploy the version of the site that uses it.
3. Sign in on the live site, add a paper to the to-do list, complete it and remove it.

A preview must not use the production API or database. Give previews their own, or expect past papers and profiles to show an error there.

## Go back

- **Site:** in Vercel, promote the previous deployment.
- **API:** in Render, roll back to the previous deployment.
- **Database:** see [Back up and restore](database-migrations.md).
- **Leaked database password:** run `ALTER ROLE cs_revision_api PASSWORD 'NEW'` in Neon, then change `SPRING_DATASOURCE_PASSWORD` in Render.
