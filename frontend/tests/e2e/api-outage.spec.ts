import { createServer, type Server } from "node:http";
import type { Page } from "@playwright/test";
import { expect, signUp, test } from "./fixtures";
import { OUTAGE_API_PORT, OUTAGE_APP_PORT } from "./environment.mjs";

// The site at OUTAGE_APP_PORT reaches the API through this server, which can refuse
// requests or leave them unanswered. There is only one, so tests take turns.
test.describe.configure({ mode: "serial" });
test.use({ baseURL: `http://localhost:${OUTAGE_APP_PORT}` });

const SERIES = "/past-papers/igcse?series=2024-mj";
const PROGRESS = "/api/v1/me/progress";

type Failure = { path: string; how: "refuse" | "hang" } | null;
let failure: Failure = null;
let server: Server;

test.beforeAll(async () => {
  server = createServer(async (request, response) => {
    if (failure && request.url!.startsWith(failure.path)) {
      if (failure.how === "refuse") response.writeHead(503).end();
      return;
    }
    const { authorization } = request.headers;
    const answer = await fetch(`${process.env.SPRING_API_URL}${request.url}`, {
      method: request.method,
      headers: authorization ? { authorization } : {},
    });
    response.writeHead(answer.status, { "Content-Type": "application/json" });
    response.end(Buffer.from(await answer.arrayBuffer()));
  });
  await new Promise<void>((done) => server.listen(OUTAGE_API_PORT, done));
});

test.afterAll(async () => {
  server.closeAllConnections();
  await new Promise((done) => server.close(done));
});

test.beforeEach(() => {
  failure = null;
});

/** Cookies do not depend on the port, so this also signs in to the other copy. */
const signIn = (page: Page) => signUp(page, process.env.BETTER_AUTH_URL!);

const paper11 = (page: Page) =>
  page.locator('[data-slot="card"]').filter({ hasText: "Paper 11" });

test("past papers recover after the API was unavailable", async ({ page }) => {
  failure = { path: "/", how: "refuse" };
  await page.goto(SERIES);
  await expect(
    page.getByRole("heading", { name: "Past papers are temporarily unavailable" })
  ).toBeVisible();

  failure = null;
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(paper11(page)).toBeVisible();
});

test("paper search retries without losing its query", async ({ page }) => {
  failure = { path: "/api/v1/papers/search", how: "refuse" };
  await page.goto("/past-papers/search?q=0478_s24_qp_11");
  await expect(page.getByRole("heading", { name: "Paper search is temporarily unavailable" })).toBeVisible();
  failure = null;
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(page).toHaveURL(/\?q=0478_s24_qp_11$/);
  await expect(page.getByRole("heading", { name: "1 result" })).toBeVisible();
});

test("progress that cannot be read is an error, not an empty list", async ({
  page,
}) => {
  await signIn(page);
  failure = { path: PROGRESS, how: "refuse" };
  await page.goto("/profile");
  await expect(
    page.getByRole("heading", { name: "Your profile is temporarily unavailable" })
  ).toBeVisible();
  await page.goto(SERIES);
  await expect(
    page.getByRole("heading", { name: "Past papers are temporarily unavailable" })
  ).toBeVisible();

  failure = null;
  await page.goto("/profile");
  await expect(page.getByRole("heading", { name: "Test Student" })).toBeVisible();
});

test("a change that gets no answer is reported as failed", async ({ page }) => {
  await signIn(page);
  await page.goto(SERIES);
  failure = { path: PROGRESS, how: "hang" };
  await paper11(page).getByRole("button", { name: "Add to To-do" }).click();

  await expect(
    page.getByText("Failed to add paper. Please try again.")
  ).toBeVisible({ timeout: 15_000 });
  failure = null;
  await page.reload();
  await expect(
    paper11(page).getByRole("button", { name: "Add to To-do" })
  ).toBeVisible();
});
