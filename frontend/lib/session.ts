import { cache } from "react";
import { headers } from "next/headers";
import { auth } from "./auth";

/**
 * The current session, looked up once per request. Pages that call this render
 * on every request, so do not use it in the root layout.
 */
export const getSession = cache(async () =>
  auth.api.getSession({ headers: await headers() })
);
