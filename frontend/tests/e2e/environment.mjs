// Shared by playwright.config.ts, the tests and run.mjs.

export const databaseUrl =
  process.env.TEST_DATABASE_URL ??
  "postgresql://postgres:postgres@127.0.0.1:5432/cs_revision_test";

const url = new URL(databaseUrl);

// The tests create users, so they must never run against a remote database.
if (!["localhost", "127.0.0.1"].includes(url.hostname)) {
  throw new Error("TEST_DATABASE_URL must point to a local database.");
}

/** The same database for Java. */
export const jdbc = {
  url: `jdbc:postgresql://${url.host}${url.pathname}`,
  username: decodeURIComponent(url.username),
  password: decodeURIComponent(url.password),
};

export const APP_PORT = 3100;
export const API_PORT = 3101;
/** A second copy of the site, and the API address it uses. */
export const OUTAGE_APP_PORT = 3102;
export const OUTAGE_API_PORT = 3103;
