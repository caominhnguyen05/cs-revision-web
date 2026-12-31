import { prisma } from "./prisma";

export type PaperLists = { todo: string[]; completed: string[] };

export const getPaperLists = async (userId: string): Promise<PaperLists> => {
  const rows = await prisma.userPaper.findMany({
    where: { userId },
    select: { paperId: true, status: true },
    // Unknown completion dates come first. To-do rows never have one.
    orderBy: [
      { completedAt: { sort: "asc", nulls: "first" } },
      { createdAt: "asc" },
    ],
  });
  const idsWith = (status: "TODO" | "COMPLETED") =>
    rows.filter((row) => row.status === status).map((row) => row.paperId);

  return { todo: idsWith("TODO"), completed: idsWith("COMPLETED") };
};

/** Does nothing if the paper is already to-do or completed. */
export const addTodo = async (userId: string, paperId: string) => {
  await prisma.userPaper.createMany({
    data: { userId, paperId, status: "TODO" },
    skipDuplicates: true,
  });
};

/** Completing a paper again keeps the first completion time. */
export const complete = async (userId: string, paperId: string) => {
  const completed = { status: "COMPLETED", completedAt: new Date() } as const;

  // Insert before updating: whichever row exists, it ends up completed.
  await prisma.$transaction([
    prisma.userPaper.createMany({
      data: { userId, paperId, ...completed },
      skipDuplicates: true,
    }),
    prisma.userPaper.updateMany({
      where: { userId, paperId, status: "TODO" },
      data: completed,
    }),
  ]);
};

export const removeTodo = async (userId: string, paperId: string) => {
  await prisma.userPaper.deleteMany({
    where: { userId, paperId, status: "TODO" },
  });
};

export const removeCompleted = async (userId: string, paperId: string) => {
  await prisma.userPaper.deleteMany({
    where: { userId, paperId, status: "COMPLETED" },
  });
};
