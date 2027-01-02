import { defaults, Pool, TypeOverrides } from "pg";

// The columns are "timestamp without time zone" and hold UTC. By default pg
// writes and reads them in the server's own time zone.
defaults.parseInputDatesAsUTC = true;
const TIMESTAMP = 1114;
const types = new TypeOverrides();
types.setTypeParser(
  TIMESTAMP,
  (value) => new Date(`${value.replace(" ", "T")}Z`)
);

/**
 * pg checks the server certificate for "require" today but plans to stop, so
 * ask for the check by name. Neon's connection strings say "require".
 */
const connectionString = () => {
  const url = new URL(process.env.DATABASE_URL!);
  if (url.searchParams.get("sslmode") === "require") {
    url.searchParams.set("sslmode", "verify-full");
  }
  return url.toString();
};

const createPool = () => {
  const pool = new Pool({
    connectionString: connectionString(),
    types,
    max: 5,
    idleTimeoutMillis: 5_000,
    connectionTimeoutMillis: 10_000,
    query_timeout: 15_000,
  });
  // The database may close an idle connection. The pool replaces it, but
  // without a listener the event would stop the process.
  pool.on("error", (error) =>
    console.error("Idle database connection closed:", error.message)
  );
  return pool;
};

const globalForAuth = globalThis as unknown as { authPool?: Pool };

/** Used only by Better Auth. The API owns all other data. */
export const authPool = globalForAuth.authPool ?? createPool();

// Reuse the pool across hot reloads so development does not exhaust connections.
if (process.env.NODE_ENV !== "production") globalForAuth.authPool = authPool;
