import { Pool } from "pg";
import { databaseUrl } from "./environment.mjs";

// Looks behind the site, for what no page shows. The database does the date
// arithmetic, so these checks do not depend on how the site handles time zones.
const pool = new Pool({
  connectionString: databaseUrl,
  max: 2,
  allowExitOnIdle: true,
});

/** Runs SQL such as: sql`SELECT * FROM "user" WHERE "email" = ${email}` */
export const sql = async <Row extends object>(
  text: TemplateStringsArray,
  ...values: unknown[]
): Promise<Row[]> => {
  const query = text.reduce((all, part, index) => `${all}$${index}${part}`);
  return (await pool.query<Row>(query, values)).rows;
};

/** Moves the end of the user's sessions to some minutes from now. */
export const setSessionExpiry = (email: string, minutes: number) =>
  sql`
    UPDATE "session"
    SET "expiresAt" = now() AT TIME ZONE 'UTC' + ${minutes} * interval '1 minute'
    WHERE "userId" = (SELECT "id" FROM "user" WHERE "email" = ${email})`;
