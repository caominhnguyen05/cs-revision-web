import { prisma } from "../../lib/prisma";
import { addTodo, complete, getPaperLists } from "../../lib/progress";
import { expect, PASSWORD, test } from "./fixtures";

// Creates the data that the move from Prisma to Flyway must not change, through
// the current sign-up and progress code. To get a database that holds only this
// data, run it alone against one that has only been migrated:
//   TEST_DATABASE_URL=<local database> npm run test:e2e -- legacy-fixture

const emails = {
  one: "legacy-one@example.test",
  two: "legacy-two@example.test",
};
const [A, B, C, D] = [
  "0478_s24_qp_11",
  "0478_s24_qp_12",
  "9618_w23_qp_41",
  "9618_s23_qp_21",
];

test("the pre-migration data is complete and usable", async ({
  page,
  baseURL,
}) => {
  await prisma.user.deleteMany({
    where: { email: { in: Object.values(emails) } },
  });

  const post = async (path: string, data: object) => {
    const response = await page.request.post(`/api/auth/${path}`, {
      headers: { Origin: baseURL! },
      data,
    });
    expect(response.ok(), path).toBe(true);
  };
  const createUser = async (email: string) => {
    await post("sign-up/email", {
      name: "Legacy Student",
      email,
      password: PASSWORD,
    });
    return prisma.user.findUniqueOrThrow({ where: { email } });
  };

  // Student two: overlapping papers and a session that has expired. Do not open
  // a page with that session: Better Auth would delete the row.
  const two = await createUser(emails.two);
  await prisma.session.updateMany({
    where: { userId: two.id },
    data: { expiresAt: new Date("2026-01-01T00:00:00Z") },
  });
  await addTodo(two.id, B);
  await complete(two.id, A);

  // Student one: a linked provider, a valid session and every kind of row.
  const one = await createUser(emails.one);
  await prisma.account.create({
    data: {
      id: `legacy-google-${one.id}`,
      accountId: "legacy-google-account",
      providerId: "google",
      userId: one.id,
    },
  });
  await addTodo(one.id, B);
  await addTodo(one.id, A);
  await complete(one.id, C);
  // Completed before completion dates were recorded.
  await prisma.userPaper.create({
    data: { userId: one.id, paperId: D, status: "COMPLETED" },
  });

  expect(await getPaperLists(one.id)).toEqual({
    todo: [B, A],
    completed: [D, C],
  });
  expect(await getPaperLists(two.id)).toEqual({ todo: [B], completed: [A] });

  const accounts = await prisma.account.findMany({
    where: { userId: one.id },
    orderBy: { providerId: "asc" },
    select: { providerId: true },
  });
  expect(accounts).toEqual([
    { providerId: "credential" },
    { providerId: "google" },
  ]);
  await page.goto("/profile");
  await expect(page.getByRole("heading", { name: one.name })).toBeVisible();

  const now = new Date();
  const sessions = (userId: string, expiresAt: object) =>
    prisma.session.count({ where: { userId, expiresAt } });
  expect(await sessions(one.id, { gt: now })).toBe(1);
  expect(await sessions(two.id, { lt: now })).toBe(1);
});
