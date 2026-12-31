import type { Page } from "@playwright/test";
import { prisma } from "../../lib/prisma";
import { expect, signUp, test } from "./fixtures";

const SERIES = "/past-papers/igcse?series=2024-mj";

const paperCard = (page: Page, number: string) =>
  page
    .locator('[data-slot="card"]')
    .filter({ hasText: `Paper ${number}` });

test("two students do not see or change each other's progress", async ({
  browser,
  page: first,
  baseURL,
}) => {
  const secondContext = await browser.newContext();
  const second = await secondContext.newPage();
  await signUp(first, baseURL!);
  await signUp(second, baseURL!);

  await first.goto(SERIES);
  await paperCard(first, "11")
    .getByRole("button", { name: "Add to To-do" })
    .click();
  await expect(
    paperCard(first, "11").getByRole("button", { name: "Remove from To-do" })
  ).toBeVisible();

  // The second student sees nothing, then adds and removes the same paper.
  await second.goto(SERIES);
  await paperCard(second, "11")
    .getByRole("button", { name: "Add to To-do" })
    .click();
  await paperCard(second, "11")
    .getByRole("button", { name: "Remove from To-do" })
    .click();
  await expect(
    paperCard(second, "11").getByRole("button", { name: "Add to To-do" })
  ).toBeVisible();

  await first.reload();
  await expect(
    paperCard(first, "11").getByRole("button", { name: "Remove from To-do" })
  ).toBeVisible();
  await secondContext.close();
});

test("a signed-out visitor cannot save a paper", async ({ page }) => {
  await page.goto(SERIES);
  await paperCard(page, "11")
    .getByRole("button", { name: "Add to To-do" })
    .click();

  await expect(
    page.getByText("Failed to add paper. Please try again.")
  ).toBeVisible();
  await expect(
    paperCard(page, "11").getByRole("button", { name: "Add to To-do" })
  ).toBeVisible();
});

test("an expired session cannot open the profile or save a paper", async ({
  page,
  baseURL,
}) => {
  const { email } = await signUp(page, baseURL!);
  await page.goto(SERIES);
  await prisma.session.updateMany({
    where: { user: { email } },
    data: { expiresAt: new Date(Date.now() - 1000) },
  });

  await paperCard(page, "11")
    .getByRole("button", { name: "Add to To-do" })
    .click();
  await expect(
    page.getByText("Failed to add paper. Please try again.")
  ).toBeVisible();
  expect(await prisma.userPaper.count({ where: { user: { email } } })).toBe(0);

  await page.goto("/profile");
  await expect(page).toHaveURL("/auth");
});

test("a session cookie stops working after signing out", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  const cookies = await page.context().cookies();
  const response = await page.request.post("/api/auth/sign-out", {
    headers: { Origin: baseURL! },
    data: {},
  });
  expect(response.ok()).toBe(true);

  await page.context().addCookies(cookies);
  await page.goto("/profile");
  await expect(page).toHaveURL("/auth");
});
