import { expect, signUp, test } from "./fixtures";

const PAPER_ID = "0478_s24_qp_11";

test("a student can plan, complete and unmark a paper", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);

  await page.goto("/past-papers/igcse?series=2024-mj");
  const card = page
    .locator('[data-slot="card"]')
    .filter({ hasText: "Paper 11" });
  await card.getByRole("button", { name: "Add to To-do" }).click();
  await expect(
    card.getByRole("button", { name: "Remove from To-do" })
  ).toBeVisible();

  await page.goto("/profile");
  await page.getByRole("button", { name: "Todo Past Papers" }).click();
  await expect(page.getByText(PAPER_ID, { exact: true })).toBeVisible();
  await expect(page.getByRole("link", { name: "View Paper" })).toHaveAttribute(
    "href",
    `https://pastpapers.co/cie/IGCSE/Computer-Science-0478/2024-May-June/${PAPER_ID}.pdf`
  );
  await page.getByRole("button", { name: "Mark as Complete" }).click();
  await expect(page.getByText("Your to-do list is empty.")).toBeVisible();

  // Reload to prove the change was saved, not just shown.
  await page.reload();
  await page.getByRole("button", { name: "Completed Papers" }).click();
  await expect(page.getByRole("heading", { level: 1 })).toHaveText(
    "Completed Papers"
  );
  await expect(page.getByText(PAPER_ID, { exact: true })).toBeVisible();
  await page.getByRole("button", { name: "Unmark Completed" }).click();
  await expect(page.getByText("No completed papers yet")).toBeVisible();
});

test("papers can be filtered by paper number", async ({ page }) => {
  await page.goto("/past-papers/igcse?series=2024-mj");
  const cards = page.locator('[data-slot="card"]');
  await expect(cards).toHaveCount(6);

  await page.getByRole("tab", { name: "Paper 2" }).click();
  await expect(cards).toHaveCount(3);
  await expect(cards.first()).toContainText("Paper 21");
});

test("changing series keeps the selected tab and causes no failed requests", async ({
  page,
}) => {
  const failed: string[] = [];
  page.on("response", (response) => {
    if (response.status() >= 500) failed.push(response.url());
  });

  await page.goto("/past-papers/igcse?series=2024-mj", {
    waitUntil: "networkidle",
  });
  await page.getByRole("tab", { name: "Paper 2" }).click();
  await page.getByRole("link", { name: "2023 May/June" }).click();

  await expect(page.getByRole("heading", { level: 1 })).toContainText(
    "2023 May/June"
  );
  const cards = page.locator('[data-slot="card"]');
  await expect(cards.first()).toContainText("Paper 21");
  await expect(
    cards.first().getByRole("link", { name: "QP" })
  ).toHaveAttribute("href", /0478_s23_qp_21\.pdf$/);
  expect(failed).toEqual([]);
});

test("an unknown program returns 404", async ({ request }) => {
  const response = await request.get("/past-papers/banana");
  expect(response.status()).toBe(404);
});
