import type { Page } from "@playwright/test";
import { setSessionExpiry, sql } from "./database";
import { expect, PASSWORD, signUp, test } from "./fixtures";

const PAPER = "0478_s24_qp_11"; // 75 marks
const SERIES = "/past-papers/igcse?series=2024-mj";

const history = (paperId = PAPER) => `/profile/attempts/${paperId}`;
const signInPage = (paperId = PAPER) => `/auth?paper=${paperId}`;
const marks = (page: Page) => page.getByLabel(/^Marks out of/);
// Within the list, because notifications are list items too.
const items = (page: Page) =>
  page.getByRole("list", { name: "Attempts" }).getByRole("listitem");
const save = (page: Page) => page.getByRole("button", { name: "Save attempt" });

const record = async (page: Page, value: number, date?: string) => {
  const count = await items(page).count();
  await marks(page).fill(String(value));
  if (date) await page.getByLabel("Date").fill(date);
  await save(page).click();
  await expect(items(page)).toHaveCount(count + 1);
};

/** The site's own list of completed papers, as text. */
const completed = async (page: Page) => {
  await page.goto("/profile?tab=completed");
  return page.locator('[data-slot="card"]');
};

test("a student records, corrects and deletes attempts at a to-do paper", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  await page.goto(SERIES);
  const card = page
    .locator('[data-slot="card"]')
    .filter({ hasText: "Paper 11" });
  await card.getByRole("button", { name: "Add to To-do" }).click();
  await expect(
    card.getByRole("button", { name: "Remove from To-do" })
  ).toBeVisible();
  await card.getByRole("link", { name: "Record attempt" }).click();

  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Paper 11");
  await expect(
    page.getByText("IGCSE Computer Science (0478), 2024 May/June, 75 marks")
  ).toBeVisible();
  await record(page, 60, "2026-12-01");
  await expect(marks(page)).toHaveValue("");
  await record(page, 45, "2026-12-20");
  await expect(items(page)).toHaveText([
    /20 Dec 2026.*45 out of 75 \(60%\)/,
    /1 Dec 2026.*60 out of 75 \(80%\)/,
  ]);
  const summary = page.getByRole("definition");
  await expect(summary).toHaveText([/80%/, /60%/]);

  // The first save completed the paper.
  await page.goto("/profile?tab=todo");
  await expect(page.getByText("Your to-do list is empty.")).toBeVisible();
  const entry = await completed(page);
  await expect(entry).toContainText(PAPER);
  await expect(
    page.getByRole("button", { name: "Unmark Completed" })
  ).toHaveCount(0);
  await entry.getByRole("link", { name: "History" }).click();

  await page
    .getByRole("button", { name: "Edit attempt of 20 Dec 2026" })
    .click();
  const form = items(page).first();
  await form.getByLabel("Marks out of 75").fill("75");
  await form.getByLabel("Date").fill("2026-11-30");
  await form.getByRole("button", { name: "Save changes" }).click();
  await expect(items(page)).toHaveText([/60 out of 75/, /30 Nov 2026.*100%/]);
  await expect(summary).toHaveText([/100%/, /80%/]);

  for (const [date, effect] of [
    ["1 Dec 2026", "The paper stays completed"],
    ["30 Nov 2026", "It is the only one"],
  ]) {
    await page
      .getByRole("button", { name: `Delete attempt of ${date}` })
      .click();
    await expect(page.getByText(effect)).toBeVisible();
    await page.getByRole("button", { name: "Delete attempt", exact: true }).click();
    await expect(
      page.getByRole("button", { name: `Delete attempt of ${date}` })
    ).toHaveCount(0);
  }
  await expect(page.getByRole("heading", { name: "History" })).toBeFocused();

  // Neither completed nor back on the to-do list.
  await completed(page);
  await expect(page.getByText("No completed papers yet")).toBeVisible();
  await page.goto("/profile?tab=todo");
  await expect(page.getByText("Your to-do list is empty.")).toBeVisible();
});

test("a paper the student marked stays completed without its attempts", async ({
  page,
  baseURL,
}) => {
  const { email } = await signUp(page, baseURL!);
  // No page marks a paper without a date: old rows have none.
  await sql`
    INSERT INTO "user_paper" ("userId", "paperId", "status", "completedAt")
    SELECT "id", ${PAPER}, 'COMPLETED', NULL FROM "user" WHERE "email" = ${email}`;

  // A tab that was open before the attempt still offers Unmark.
  const stale = await page.context().newPage();
  await completed(stale);
  await page.goto(history());
  await record(page, 0);
  await stale.getByRole("button", { name: "Unmark Completed" }).click();
  await expect(
    stale.getByText("This paper has recorded attempts, so it stays completed.")
  ).toBeVisible();
  await expect(stale.getByRole("link", { name: "History" })).toBeVisible();

  await page.getByRole("button", { name: /^Delete attempt of/ }).click();
  await page.getByRole("button", { name: "Delete attempt", exact: true }).click();
  await expect(items(page)).toHaveCount(0);
  await completed(page);
  await expect(
    page.getByRole("button", { name: "Unmark Completed" })
  ).toBeVisible();
});

test("the form refuses wrong marks and dates and keeps what was typed", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  await page.goto(history());
  const today = await page.evaluate(() => {
    const now = new Date();
    now.setMinutes(now.getMinutes() - now.getTimezoneOffset());
    return now.toISOString().slice(0, 10);
  });
  await expect(page.getByLabel("Date")).toHaveValue(today);

  for (const value of ["", "12.5", "76", "-1"]) {
    await marks(page).fill(value);
    await save(page).click();
    await expect(marks(page)).toHaveAccessibleDescription(
      "Enter a whole number from 0 to 75."
    );
    await expect(marks(page)).toBeFocused();
    await expect(marks(page)).toHaveValue(value);
  }
  await marks(page).fill("75");
  await page.getByLabel("Date").fill("2999-01-01");
  await save(page).click();
  await expect(page.getByText("The date cannot be in the future.")).toBeVisible();
  await expect(marks(page)).toHaveValue("75");
  await page.reload();
  await expect(items(page)).toHaveCount(0);
});

test("two equal attempts on one day are both kept, a double click is not", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  await page.goto(history());
  await marks(page).fill("50");
  await save(page).dblclick();
  await expect(items(page)).toHaveCount(1);
  await record(page, 50);

  await page.reload();
  await expect(items(page)).toHaveCount(2);
});

test("an expired session asks to sign in and keeps what was typed", async ({
  page,
  baseURL,
}) => {
  const { email } = await signUp(page, baseURL!);
  await page.goto(history());
  await setSessionExpiry(email, -1);
  await marks(page).fill("33");
  await page.getByLabel("Date").fill("2026-12-05");
  await save(page).click();
  await expect(page).toHaveURL(signInPage());
  await expect(page.getByText("Your session has expired.")).toBeVisible();

  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(PASSWORD);
  await page.locator("form").getByRole("button", { name: "Sign In" }).click();
  await expect(page).toHaveURL(history());
  await expect(marks(page)).toHaveValue("33");
  await expect(page.getByLabel("Date")).toHaveValue("2026-12-05");
  await save(page).click();
  await expect(items(page)).toHaveText([/5 Dec 2026.*33 out of 75/]);
  await page.reload();
  await expect(marks(page)).toHaveValue("");
});

test("editing an attempt that another tab deleted refreshes the list", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  await page.goto(history());
  await record(page, 20);
  const stale = await page.context().newPage();
  await stale.goto(history());
  await stale.getByRole("button", { name: /^Edit attempt of/ }).click();

  await page.getByRole("button", { name: /^Delete attempt of/ }).click();
  await page.getByRole("button", { name: "Delete attempt", exact: true }).click();
  await expect(items(page)).toHaveCount(0);

  await stale.getByRole("button", { name: "Save changes" }).click();
  await expect(
    stale.getByText("This attempt was deleted, perhaps in another tab.")
  ).toBeVisible();
  await expect(items(stale)).toHaveCount(0);
});

test("the trend needs two attempts and never mixes components", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  const points = page.locator(".recharts-line-dot");
  const needMore = page.getByText("Record at least two attempts for this");

  await page.goto("/profile?tab=progress");
  await expect(needMore).toBeVisible();

  await page.goto(history());
  await record(page, 60, "2026-12-20");
  await page.goto(history("0478_s24_qp_21"));
  await record(page, 10, "2026-12-21");
  await page.goto("/profile?tab=progress");
  await expect(needMore).toBeVisible();
  await expect(points).toHaveCount(0);

  // Another series and variant of the same component, done earlier.
  await page.goto(history("0478_s23_qp_12"));
  await record(page, 30, "2026-12-10");
  await page.goto("/profile?tab=progress");
  await expect(points).toHaveCount(2);
  await expect(page.getByRole("row")).toHaveText([
    /Date/,
    /10 Dec 2026.*Paper 12, 2023 May\/June.*\(40%\)/,
    /20 Dec 2026.*Paper 11, 2024 May\/June.*\(80%\)/,
  ]);

  await page.getByRole("combobox", { name: "Component" }).click();
  await page.getByRole("option", { name: "IGCSE (0478), Paper 2" }).click();
  await expect(needMore).toBeVisible();
  await expect(page.getByRole("row")).toHaveText([/Date/, /Paper 21/]);
});

test("attempts can be managed with the keyboard, and the focus is never lost", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  await page.goto(history());
  const press = async (...keys: string[]) => {
    for (const key of keys) await page.keyboard.press(key);
  };

  // The form first arrives hidden, behind the loading page, and then has no date.
  await expect(page.getByLabel("Date")).not.toHaveValue("");
  await marks(page).focus();
  await page.keyboard.type("40");
  await press("Enter");
  await expect(items(page)).toHaveText([/40 out of 75/]);
  await expect(marks(page)).toBeFocused();

  const edit = page.getByRole("button", { name: /^Edit attempt of/ });
  const remove = page.getByRole("button", { name: /^Delete attempt of/ });
  await edit.focus();
  await press("Enter");
  await expect(items(page).getByLabel("Marks out of 75")).toBeFocused();
  await press("ControlOrMeta+a");
  await page.keyboard.type("41");
  await press("Enter");
  await expect(items(page)).toHaveText([/41 out of 75/]);
  await expect(edit).toBeFocused();

  // Cancel has the focus first, so that Enter twice deletes nothing.
  await press("Tab", "Enter");
  const cancel = page.getByRole("button", { name: "Cancel" });
  await expect(cancel).toBeFocused();
  await press("Enter");
  await expect(remove).toBeFocused();

  await press("Enter");
  await expect(cancel).toBeFocused();
  await press("Shift+Tab", "Enter");
  await expect(items(page)).toHaveCount(0);
  await expect(page.getByRole("heading", { name: "History" })).toBeFocused();
});

test("attempts are private", async ({ browser, page, baseURL }) => {
  await page.goto(history());
  await expect(page).toHaveURL(signInPage());

  await signUp(page, baseURL!);
  await page.goto(history());
  await record(page, 70);

  const context = await browser.newContext();
  const other = await context.newPage();
  await signUp(other, baseURL!);
  await other.goto(history());
  await expect(
    other.getByText("You have not recorded an attempt at this paper yet.")
  ).toBeVisible();
  await context.close();
});

test("a paper that does not exist has no attempts page", async ({ page, baseURL }) => {
  await signUp(page, baseURL!);
  for (const id of ["0478_s24_qp_99", "nonsense"]) {
    await page.goto(history(id));
    await expect(page).toHaveURL("/"); // as for every unknown page
  }
});
