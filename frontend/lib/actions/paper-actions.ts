"use server";

import { revalidatePath } from "next/cache";
import { isPaperId } from "../paper-utils";
import * as progress from "../progress";

// Server actions are public endpoints. The functions in lib/progress.ts check
// the session, and the API checks that the paper exists. The ID becomes part of
// a URL, so it is checked here: the declared type is not enforced.
const changeProgress = async (
  change: (paperId: string) => Promise<unknown>,
  paperId: unknown
) => {
  if (!isPaperId(paperId)) throw new Error("Invalid paper ID");
  await change(paperId);

  // Pages that show progress. The page in view is refreshed by the same request.
  revalidatePath("/profile");
  revalidatePath("/past-papers/[program]", "page");
};

export const getPastPaperLists = async () => progress.getPaperLists();

export const addTodoPaper = async (paperId: string) =>
  changeProgress(progress.addTodo, paperId);

export const completePaper = async (paperId: string) =>
  changeProgress(progress.complete, paperId);

export const removeTodoPaper = async (paperId: string) =>
  changeProgress(progress.removeTodo, paperId);

export const removeCompletedPaper = async (paperId: string) =>
  changeProgress(progress.removeCompleted, paperId);
