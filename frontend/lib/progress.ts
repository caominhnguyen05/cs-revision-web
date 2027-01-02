import "server-only";

import { callApiAsUser } from "./api";

// The papers of the signed-in user. backend/openapi/progress.yml describes the
// API. Every function throws if nobody is signed in.

export type PaperLists = {
  todo: string[];
  completed: string[];
  /** The completed papers that have attempts. They cannot be unmarked. */
  attempted: string[];
};

const PROGRESS = "/api/v1/me/progress";

export const getPaperLists = async (): Promise<PaperLists> =>
  (await callApiAsUser(PROGRESS)).json();

/** Does nothing if the paper is already to-do or completed. */
export const addTodo = (paperId: string) =>
  callApiAsUser(`${PROGRESS}/${paperId}/todo`, "PUT");

/** Completing a paper again keeps the first completion time. */
export const complete = (paperId: string) =>
  callApiAsUser(`${PROGRESS}/${paperId}/completed`, "PUT");

export const removeTodo = (paperId: string) =>
  callApiAsUser(`${PROGRESS}/${paperId}/todo`, "DELETE");

/** Refused with 409 if the paper has attempts. */
export const removeCompleted = (paperId: string) =>
  callApiAsUser(`${PROGRESS}/${paperId}/completed`, "DELETE");
