"use server";

import { revalidatePath } from "next/cache";
import { ApiError } from "../api";
import {
  isAttemptId,
  isCalendarDate,
  isMarks,
  type ChangeResult,
  type Score,
} from "../attempt-utils";
import * as attempts from "../attempts";
import { isPaperId } from "../paper-utils";
import { getSession } from "../session";

// Server actions are public endpoints: the declared types are not enforced.
// They return what happened, because Next.js hides the message of an error.

const RESULTS: Record<number, ChangeResult> = {
  400: "invalid",
  401: "signed-out",
  404: "missing",
  409: "conflict",
};

const change = async (
  request: () => Promise<unknown>
): Promise<ChangeResult> => {
  let result: ChangeResult = "saved";
  try {
    if (await getSession()) await request();
    else result = "signed-out";
  } catch (error) {
    result = (error instanceof ApiError && RESULTS[error.status]) || "unknown";
    if (result === "unknown") console.error(error);
  }

  // The page in view is refreshed by the same request. After "signed-out" it
  // opens the sign-in page. Not without an answer: the page could fail too.
  if (result !== "unknown" && result !== "invalid") {
    revalidatePath("/profile");
    revalidatePath("/profile/attempts/[paperId]", "page");
    revalidatePath("/past-papers/[program]", "page");
  }
  return result;
};

/** Takes only the known fields, because the API refuses any other. */
const readScore = (score: unknown): Score | null => {
  const { marks, attemptedOn } = (score ?? {}) as Partial<Score>;
  return isMarks(marks) && isCalendarDate(attemptedOn)
    ? { marks, attemptedOn }
    : null;
};

export const recordAttempt = async (
  id: string,
  paperId: string,
  input: Score
): Promise<ChangeResult> => {
  const score = readScore(input);
  if (!isAttemptId(id) || !isPaperId(paperId) || !score) return "invalid";
  return change(() => attempts.saveAttempt(id, paperId, score));
};

export const correctAttempt = async (
  id: string,
  input: Score
): Promise<ChangeResult> => {
  const score = readScore(input);
  if (!isAttemptId(id) || !score) return "invalid";
  return change(() => attempts.editAttempt(id, score));
};

/** "missing" means that it was deleted before, perhaps by a request without an answer. */
export const deleteAttempt = async (id: string): Promise<ChangeResult> => {
  if (!isAttemptId(id)) return "invalid";
  return change(() => attempts.deleteAttempt(id));
};
