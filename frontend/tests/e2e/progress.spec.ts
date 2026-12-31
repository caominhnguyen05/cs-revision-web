import { randomUUID } from "node:crypto";
import { parseFileName } from "../../lib/paper-utils";
import papersData from "../../lib/papers-data";
import { prisma } from "../../lib/prisma";
import {
  addTodo,
  complete,
  getPaperLists,
  removeCompleted,
  removeTodo,
} from "../../lib/progress";
import { expect, test } from "./fixtures";

const A = "0478_s24_qp_11";
const B = "0478_s24_qp_12";
const C = "9618_w23_qp_41";

const createUser = async () => {
  const id = randomUUID();
  await prisma.user.create({
    data: { id, name: "Test Student", email: `${id}@example.test` },
  });
  return id;
};

const findRow = (userId: string, paperId: string) =>
  prisma.userPaper.findUnique({
    where: { userId_paperId: { userId, paperId } },
  });

test("lists keep the order in which papers were added and completed", async () => {
  const user = await createUser();
  for (const paper of [C, A, B]) await addTodo(user, paper);
  expect(await getPaperLists(user)).toEqual({ todo: [C, A, B], completed: [] });

  await complete(user, B);
  await complete(user, C);
  expect(await getPaperLists(user)).toEqual({ todo: [A], completed: [B, C] });
});

test("adding a completed paper leaves it completed", async () => {
  const user = await createUser();
  await complete(user, A);
  await addTodo(user, A);
  expect(await getPaperLists(user)).toEqual({ todo: [], completed: [A] });
});

test("completing twice keeps the first completion time", async () => {
  const user = await createUser();
  await complete(user, A);
  const first = await findRow(user, A);
  await complete(user, A);

  expect(first?.completedAt).toBeInstanceOf(Date);
  expect((await findRow(user, A))?.completedAt).toEqual(first?.completedAt);
});

test("completing a to-do paper keeps the time it was added", async () => {
  const user = await createUser();
  await addTodo(user, A);
  const added = await findRow(user, A);
  await complete(user, A);

  expect((await findRow(user, A))?.createdAt).toEqual(added?.createdAt);
});

test("unknown completion dates stay unknown and come first", async () => {
  const user = await createUser();
  await complete(user, A);
  await prisma.userPaper.create({
    data: { userId: user, paperId: B, status: "COMPLETED" },
  });
  await complete(user, B);

  expect((await findRow(user, B))?.completedAt).toBeNull();
  expect((await getPaperLists(user)).completed).toEqual([B, A]);
});

test("removing a paper that is not in a list does nothing", async () => {
  const user = await createUser();
  await removeTodo(user, A);
  await removeCompleted(user, "0478_s24_qp_99");
  expect(await getPaperLists(user)).toEqual({ todo: [], completed: [] });
});

test("removing only affects the matching list", async () => {
  const user = await createUser();
  await addTodo(user, A);
  await complete(user, B);

  await removeCompleted(user, A);
  await removeTodo(user, B);
  expect(await getPaperLists(user)).toEqual({ todo: [A], completed: [B] });

  await removeTodo(user, A);
  await removeCompleted(user, B);
  expect(await getPaperLists(user)).toEqual({ todo: [], completed: [] });
});

test("simultaneous changes are all kept", async () => {
  const user = await createUser();
  const papers = papersData.papers
    .slice(0, 20)
    .map((p) => p.qp.replace(".pdf", ""));
  await Promise.all(papers.map((paper) => addTodo(user, paper)));
  await Promise.all([
    ...papers.slice(0, 10).map((paper) => complete(user, paper)),
    // Repeating a request must not fail or create a second entry.
    ...papers.slice(0, 10).map((paper) => complete(user, paper)),
  ]);

  const lists = await getPaperLists(user);
  expect(lists.completed.toSorted()).toEqual(papers.slice(0, 10).toSorted());
  expect(lists.todo.toSorted()).toEqual(papers.slice(10).toSorted());
});

test("progress is separate for each user and deleted with them", async () => {
  const [first, second] = [await createUser(), await createUser()];
  await addTodo(first, A);
  await complete(second, A);
  await prisma.user.delete({ where: { id: first } });

  expect(await prisma.userPaper.count({ where: { userId: first } })).toBe(0);
  expect(await getPaperLists(second)).toEqual({ todo: [], completed: [A] });
});

test("the database rejects unknown papers and to-do rows with a date", async () => {
  const user = await createUser();
  await expect(addTodo(user, "0478_s24_qp_99")).rejects.toThrow();
  await expect(
    prisma.userPaper.create({
      data: {
        userId: user,
        paperId: A,
        status: "TODO",
        completedAt: new Date(),
      },
    })
  ).rejects.toThrow();
});

test("the catalogue file and the Paper table match", async () => {
  const expected = papersData.papers.map(({ program, qp }) => {
    const id = qp.replace(".pdf", "");
    const number = id.split("_")[3];
    const { fullYear, seriesSlug } = parseFileName(qp)!;
    return {
      id,
      program: program === "a-level" ? "A_LEVEL" : "IGCSE",
      year: fullYear,
      season: seriesSlug.endsWith("mj") ? "MAY_JUNE" : "OCT_NOV",
      component: Number(number[0]),
      variant: Number(number[1]),
    };
  });
  const byId = (a: { id: string }, b: { id: string }) =>
    a.id < b.id ? -1 : 1;

  const actual = await prisma.paper.findMany();
  expect(actual.toSorted(byId)).toEqual(expected.toSorted(byId));
});
