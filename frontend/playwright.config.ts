import { defineConfig, devices } from "@playwright/test";

const PORT = 3100;
const baseURL = `http://localhost:${PORT}`;
const databaseUrl =
  process.env.TEST_DATABASE_URL ??
  "postgresql://postgres:postgres@127.0.0.1:5432/cs_revision_test";

// The tests create users, so they must never run against a remote database.
if (!["localhost", "127.0.0.1"].includes(new URL(databaseUrl).hostname)) {
  throw new Error("TEST_DATABASE_URL must point to a local database.");
}

const appEnv = {
  DATABASE_URL: databaseUrl,
  BETTER_AUTH_URL: baseURL,
  BETTER_AUTH_SECRET: "e2e-only-secret-do-not-use-in-production",
  GITHUB_CLIENT_ID: "e2e-placeholder",
  GITHUB_CLIENT_SECRET: "e2e-placeholder",
  GOOGLE_CLIENT_ID: "e2e-placeholder",
  GOOGLE_CLIENT_SECRET: "e2e-placeholder",
};

// Tests that import server code use these too. Without them, Prisma would read
// DATABASE_URL from .env, which may point to a real database.
Object.assign(process.env, appEnv);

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
  webServer: {
    command: `npx next start -p ${PORT}`,
    url: `${baseURL}/books`,
    // Never reuse a running server: it could be connected to another database.
    reuseExistingServer: false,
    timeout: 60_000,
    env: {
      ...appEnv,
      // Answers for Google and GitHub, so no test contacts them.
      NODE_OPTIONS: "--import=./tests/e2e/mock-oauth.mjs",
      // Not UTC, so a date stored or read in local time fails a test.
      TZ: "Asia/Ho_Chi_Minh",
    },
  },
});
