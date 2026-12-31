import { defineConfig, devices } from "@playwright/test";

const PORT = 3100;
const baseURL = `http://localhost:${PORT}`;
const springPort = 3101;
const springOrigin = `http://127.0.0.1:${springPort}`;
const databaseUrl =
  process.env.TEST_DATABASE_URL ??
  "postgresql://postgres:postgres@127.0.0.1:5432/cs_revision_test";

// The tests create users, so they must never run against a remote database.
const database = new URL(databaseUrl);
if (!["localhost", "127.0.0.1"].includes(database.hostname)) {
  throw new Error("TEST_DATABASE_URL must point to a local database.");
}

// Tests that import the Prisma client use this too. Without it, Prisma would
// read DATABASE_URL from .env, which may point to a real database.
process.env.DATABASE_URL = databaseUrl;
process.env.TEST_SPRING_API_URL = springOrigin;

export default defineConfig({
  testDir: "tests/e2e",
  // One baseline for every operating system: it is text, not screenshots.
  snapshotPathTemplate: "{testDir}/baseline/{arg}{ext}",
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  use: { baseURL, trace: "retain-on-failure" },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
  // Apply the Flyway migrations to the database first: see the README.
  webServer: [{
    command: "java -jar ../backend/target/backend.jar",
    url: `${springOrigin}/actuator/health/readiness`,
    reuseExistingServer: false,
    timeout: 60_000,
    env: {
      PORT: String(springPort),
      SPRING_DATASOURCE_URL: `jdbc:postgresql://${database.host}${database.pathname}`,
      SPRING_DATASOURCE_USERNAME: decodeURIComponent(database.username),
      SPRING_DATASOURCE_PASSWORD: decodeURIComponent(database.password),
    },
  }, {
    command: `npx next start -p ${PORT}`,
    url: `${baseURL}/books`,
    // Never reuse a running server: it could be connected to another database.
    reuseExistingServer: false,
    timeout: 60_000,
    env: {
      DATABASE_URL: databaseUrl,
      SPRING_API_URL: springOrigin,
      BETTER_AUTH_URL: baseURL,
      BETTER_AUTH_SECRET: "e2e-only-secret-do-not-use-in-production",
      GITHUB_CLIENT_ID: "e2e-placeholder",
      GITHUB_CLIENT_SECRET: "e2e-placeholder",
      GOOGLE_CLIENT_ID: "e2e-placeholder",
      GOOGLE_CLIENT_SECRET: "e2e-placeholder",
    },
  }],
});
