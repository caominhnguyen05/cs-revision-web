"use server";

import { revalidatePath } from "next/cache";
import { auth } from "../auth";
import { prisma } from "../prisma";
import { isKnownPaperId } from "../paper-utils";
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
const assertKnownPaper = (paperId: unknown) => {
  if (!isKnownPaperId(paperId)) {
    throw new Error("Unknown paper");
  }
};

const assertString = (paperId: unknown) => {
  if (typeof paperId !== "string") {
    throw new Error("Invalid paper ID");
  }
};

export const getPastPaperLists = async () => {
  const userId = await requireUserId();

  const userWithPapers = await prisma.user.findUnique({
    where: { id: userId },
    select: {
      todoPastPapers: true,
      completedPastPapers: true,
    },
  });
  return {
    todo: userWithPapers?.todoPastPapers ?? [],
    completed: userWithPapers?.completedPastPapers ?? [],
  };
};

export const addTodoPaper = async (paperId: string) => {
  const userId = await requireUserId();
  assertKnownPaper(paperId);

  await prisma.$transaction(async (tx) => {
    const user = await tx.user.findUnique({
      where: { id: userId },
      select: { todoPastPapers: true },
    });

    if (user && !user.todoPastPapers.includes(paperId)) {
      await tx.user.update({
        where: { id: userId },
        data: {
          todoPastPapers: {
            push: paperId,
          },
        },
      });
    }

    revalidatePath("/dashboard");
  });
};

export const completePaper = async (paperId: string) => {
  const userId = await requireUserId();
  assertKnownPaper(paperId);

  await prisma.$transaction(async (tx) => {
    const user = await tx.user.findUnique({
      where: { id: userId },
      select: { todoPastPapers: true, completedPastPapers: true },
    });

    if (!user) return;

    const newTodoList = user.todoPastPapers.filter((p) => p !== paperId);

    const newCompletedList = user.completedPastPapers.includes(paperId)
      ? user.completedPastPapers
      : [...user.completedPastPapers, paperId];

    await tx.user.update({
      where: { id: userId },
      data: {
        todoPastPapers: newTodoList,
        completedPastPapers: newCompletedList,
      },
    });

    revalidatePath("/dashboard");
  });
};

// Action to remove a paper from the todo list
export const removeTodoPaper = async (paperId: string) => {
  const userId = await requireUserId();
  assertString(paperId);

  const user = await prisma.user.findUnique({
    where: { id: userId },
    select: { todoPastPapers: true },
  });

  if (!user) return;

  const newTodoList = user.todoPastPapers.filter((p) => p !== paperId);

  await prisma.user.update({
    where: { id: userId },
    data: { todoPastPapers: newTodoList },
  });

  revalidatePath("/dashboard");
};

export const removeCompletedPaper = async (paperId: string) => {
  const userId = await requireUserId();
  assertString(paperId);

  const user = await prisma.user.findUnique({
    where: { id: userId },
    select: { completedPastPapers: true },
  });

  if (!user) return;

  const newCompletedList = user.completedPastPapers.filter(
    (p) => p !== paperId
  );

  await prisma.user.update({
    where: { id: userId },
    data: { completedPastPapers: newCompletedList },
  });
};
