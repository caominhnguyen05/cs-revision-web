import "server-only";

import { headers } from "next/headers";
import { auth } from "./auth";

const TIMEOUT = 10_000; // milliseconds

/** The API answered, but refused. Without an answer, fetch throws its own error. */
export class ApiError extends Error {
  constructor(readonly status: number, request: string) {
    super(`API answered ${status} to ${request}`);
  }
}

/**
 * Calls the Spring Boot API. Throws if it fails, so that an outage is never
 * shown as an empty list or a saved change.
 */
export const callApi = async (path: string, init: RequestInit = {}) => {
  const origin = process.env.SPRING_API_URL;
  if (!origin) throw new Error("SPRING_API_URL is not set");

  const url = new URL(path, origin);
  const response = await fetch(url, {
    ...init,
    redirect: "error", // a token must not follow a redirect to another server
    signal: AbortSignal.timeout(TIMEOUT),
  });
  if (!response.ok) {
    throw new ApiError(response.status, `${init.method ?? "GET"} ${url.pathname}`);
  }
  return response;
};

/**
 * Calls the API for the signed-in user. Creating the token checks the session,
 * so this throws if there is none.
 */
export const callApiAsUser = async (
  path: string,
  method = "GET",
  body?: object
) => {
  const { token } = await auth.api.getToken({ headers: await headers() });
  return callApi(path, {
    method,
    cache: "no-store",
    headers: {
      Authorization: `Bearer ${token}`,
      ...(body && { "Content-Type": "application/json" }),
    },
    body: body && JSON.stringify(body),
  });
};
