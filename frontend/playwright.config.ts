import { defineConfig, devices } from "@playwright/test";
import {
  API_PORT,
  APP_PORT,
  databaseUrl,
  jdbc,
  OUTAGE_API_PORT,
  OUTAGE_APP_PORT,
} from "./tests/e2e/environment.mjs";

// Run with npm run test:e2e, which prepares the database and the API first.

const baseURL = `http://localhost:${APP_PORT}`;
const apiURL = `http://localhost:${API_PORT}`;

const appEnv = {
  DATABASE_URL: databaseUrl,
  SPRING_API_URL: apiURL,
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

const java = process.env.JAVA_HOME
  ? `"${process.env.JAVA_HOME}/bin/java"`
  : "java";

const nextServer = (port: number, api: string) => ({
  command: `npx next start -p ${port}`,
  url: `http://localhost:${port}/books`,
  reuseExistingServer: false,
  timeout: 60_000,
  env: {
    ...appEnv,
    SPRING_API_URL: api,
    // Answers for Google and GitHub, so no test contacts them.
    NODE_OPTIONS: "--import=./tests/e2e/mock-oauth.mjs",
    // Not UTC, so a date stored or read in local time fails a test.
    TZ: "Asia/Ho_Chi_Minh",
  },
});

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
  // Never reuse a running server: it could be connected to another database.
  webServer: [
    {
      command: `${java} -jar ../backend/target/backend.jar`,
      url: `${apiURL}/actuator/health/readiness`,
      reuseExistingServer: false,
      timeout: 60_000,
      env: {
        PORT: String(API_PORT),
        AUTH_URL: baseURL,
        SPRING_DATASOURCE_URL: jdbc.url,
        SPRING_DATASOURCE_USERNAME: jdbc.username,
        SPRING_DATASOURCE_PASSWORD: jdbc.password,
      },
    },
    nextServer(APP_PORT, apiURL),
    // The same app behind an API that api-outage.spec.ts can break.
    nextServer(OUTAGE_APP_PORT, `http://localhost:${OUTAGE_API_PORT}`),
  ],
});
