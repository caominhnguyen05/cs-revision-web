"use server";

import { revalidatePath } from "next/cache";
import { auth } from "../auth";
import { isKnownPaperId } from "../paper-catalogue";
import * as progress from "../progress";
import { headers } from "next/headers";

const requireUserId = async () => {
  const session = await auth.api.getSession({
    headers: await headers(),
  });
  if (!session?.user) {
    throw new Error("Not authenticated");
  }
  return session.user.id;
};

// Server actions are public endpoints, so the declared types are not enforced.
const assertKnownPaper = async (paperId: unknown) => {
  if (!(await isKnownPaperId(paperId))) {
    throw new Error("Unknown paper");
  }
};

const assertString = (paperId: unknown) => {
  if (typeof paperId !== "string") {
    throw new Error("Invalid paper ID");
  }
};

// Pages that show progress. The page in view is refreshed by the same request.
const revalidateProgress = () => {
  revalidatePath("/profile");
  revalidatePath("/past-papers/[program]", "page");
};

export const getPastPaperLists = async () => {
  const userId = await requireUserId();
  return progress.getPaperLists(userId);
};

export const addTodoPaper = async (paperId: string) => {
  const userId = await requireUserId();
  await assertKnownPaper(paperId);
  await progress.addTodo(userId, paperId);
  revalidateProgress();
};

export const completePaper = async (paperId: string) => {
  const userId = await requireUserId();
  await assertKnownPaper(paperId);
  await progress.complete(userId, paperId);
  revalidateProgress();
};

export const removeTodoPaper = async (paperId: string) => {
  const userId = await requireUserId();
  assertString(paperId);
  await progress.removeTodo(userId, paperId);
  revalidateProgress();
};

export const removeCompletedPaper = async (paperId: string) => {
  const userId = await requireUserId();
  assertString(paperId);
  await progress.removeCompleted(userId, paperId);
  revalidateProgress();
};
