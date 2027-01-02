"use server";

import { revalidatePath } from "next/cache";
import { ApiError } from "../api";
import { isPaperId } from "../paper-utils";
import * as progress from "../progress";

// Pages that show progress. The page in view is refreshed by the same request.
const refreshPages = () => {
  revalidatePath("/profile");
  revalidatePath("/past-papers/[program]", "page");
};

// Server actions are public endpoints. The functions in lib/progress.ts check
// the session, and the API checks that the paper exists. The ID becomes part of
// a URL, so it is checked here: the declared type is not enforced.
const changeProgress = async (
  change: (paperId: string) => Promise<unknown>,
  paperId: unknown
) => {
  if (!isPaperId(paperId)) throw new Error("Invalid paper ID");
  await change(paperId);
  refreshPages();
};

export const addTodoPaper = async (paperId: string) =>
  changeProgress(progress.addTodo, paperId);

export const completePaper = async (paperId: string) =>
  changeProgress(progress.complete, paperId);

export const removeTodoPaper = async (paperId: string) =>
  changeProgress(progress.removeTodo, paperId);

/** Returns false if the paper stays completed because it has attempts. */
export const removeCompletedPaper = async (paperId: string) => {
  try {
    await changeProgress(progress.removeCompleted, paperId);
    return true;
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 409)) throw error;
    refreshPages(); // the page in view did not know about the attempts
    return false;
  }
};
