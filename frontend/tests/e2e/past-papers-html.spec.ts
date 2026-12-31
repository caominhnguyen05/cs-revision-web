import { expect, signUp, test } from "./fixtures";

// These tests switch JavaScript off, so they only see what the server sends.
test.use({ javaScriptEnabled: false });

const cards = '[data-slot="card"]';

test("the HTML contains the papers of the requested series", async ({
  page,
}) => {
  await page.goto("/past-papers/igcse?series=2024-mj");

  await expect(page.getByRole("heading", { level: 1 })).toContainText(
    "2024 May/June"
  );
  await expect(page.locator(cards)).toHaveCount(6);
  await expect(
    page.locator(cards).filter({ hasText: "Paper 11" }).getByRole("link").first()
  ).toHaveAttribute("href", /\/2024-May-June\/0478_s24_qp_11\.pdf$/);
});

test("an unknown series shows the latest one", async ({ page }) => {
  await page.goto("/past-papers/igcse?series=1999-mj");

  await expect(page.getByRole("heading", { level: 1 })).toContainText(
    "2025 May/June"
  );
  await expect(page.locator(cards)).not.toHaveCount(0);
});

test("the HTML shows the signed-in student's progress", async ({
  browser,
  page,
  baseURL,
}) => {
  // Save the progress in a browser that runs JavaScript.
  const context = await browser.newContext({
    baseURL,
    javaScriptEnabled: true,
  });
  const student = await context.newPage();
  await signUp(student, baseURL!);
  await student.goto("/past-papers/igcse?series=2024-mj");
  for (const name of ["Paper 11", "Paper 12"]) {
    const saved = student.locator(cards).filter({ hasText: name });
    await saved.getByRole("button", { name: "Add to To-do" }).click();
    await expect(
      saved.getByRole("button", { name: "Remove from To-do" })
    ).toBeVisible();
  }
  await student.goto("/profile");
  await student.getByRole("button", { name: "Todo Past Papers" }).click();
  await student
    .locator(cards)
    .filter({ hasText: "0478_s24_qp_12" })
    .getByRole("button", { name: "Mark as Complete" })
    .click();
  await expect(student.getByText("0478_s24_qp_12", { exact: true })).toBeHidden();
  await page.context().addCookies(await context.cookies());
  await context.close();

  await page.goto("/past-papers/igcse?series=2024-mj");
  const card = (name: string) =>
    page.locator(cards).filter({ hasText: name });

  await expect(
    card("Paper 11").getByRole("button", { name: "Remove from To-do" })
  ).toBeVisible();
  await expect(
    card("Paper 12").getByRole("button", { name: "Completed" })
  ).toBeVisible();
  await expect(
    card("Paper 13").getByRole("button", { name: "Add to To-do" })
  ).toBeVisible();
});
