import "server-only";

import { ApiError, callApiAsUser } from "./api";
import type { AttemptHistory, Score, Trend } from "./attempt-utils";

// The scores of the signed-in user. backend/openapi/attempts.yml describes the
// API. Every function throws if nobody is signed in.

const ATTEMPTS = "/api/v1/me/attempts";

/** Returns null if the paper does not exist. */
export const getAttemptHistory = async (
  paperId: string
): Promise<AttemptHistory | null> => {
  try {
    return (await callApiAsUser(`${ATTEMPTS}?paperId=${paperId}`)).json();
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) return null;
    throw error;
  }
};

/** Only the groups that have attempts. */
export const getTrends = async (): Promise<Trend[]> =>
  (await callApiAsUser(`${ATTEMPTS}/trends`)).json();

/** Repeating this with the same ID and values saves nothing twice. */
export const saveAttempt = (id: string, paperId: string, score: Score) =>
  callApiAsUser(`${ATTEMPTS}/${id}`, "PUT", { paperId, ...score });

export const editAttempt = (id: string, score: Score) =>
  callApiAsUser(`${ATTEMPTS}/${id}`, "PATCH", score);

export const deleteAttempt = (id: string) =>
  callApiAsUser(`${ATTEMPTS}/${id}`, "DELETE");
