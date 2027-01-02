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

// "lose": the API makes the change, but its answer never arrives.
type Failure = { path: string; how: "refuse" | "hang" | "lose" } | null;
let failure: Failure = null;
let server: Server;

test.beforeAll(async () => {
  server = createServer(async (request, response) => {
    const how = request.url!.startsWith(failure?.path ?? "none") && failure?.how;
    if (how === "refuse") response.writeHead(503).end();
    if (how === "refuse" || how === "hang") return;

    const chunks: Buffer[] = [];
    for await (const chunk of request) chunks.push(chunk);
    const { authorization, "content-type": type } = request.headers;
    const answer = await fetch(`${process.env.SPRING_API_URL}${request.url}`, {
      method: request.method,
      headers: {
        ...(authorization && { authorization }),
        ...(type && { "Content-Type": type }),
      },
      body: chunks.length ? Buffer.concat(chunks) : undefined,
    });
    if (how === "lose") return;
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

test("an attempt whose answer was lost can be saved again without a copy", async ({
  page,
}) => {
  await signIn(page);
  await page.goto("/profile/attempts/0478_s24_qp_11");
  const items = page
    .getByRole("list", { name: "Attempts" })
    .getByRole("listitem");
  await page.getByLabel("Marks out of 75").fill("60");

  failure = { path: "/api/v1/me/attempts/", how: "lose" };
  const save = page.getByRole("button", { name: "Save attempt" });
  await save.click();
  await expect(
    page.getByText("We could not confirm that this attempt was saved.")
  ).toBeVisible({ timeout: 15_000 });
  await expect(page.getByLabel("Marks out of 75")).toHaveValue("60");

  // Reloading shows that it was saved. The form still has the same attempt.
  failure = null;
  await page.reload();
  await expect(items).toHaveText([/60 out of 75/]);
  await expect(page.getByLabel("Marks out of 75")).toHaveValue("60");
  await save.click();
  await expect(page.getByText("Attempt saved.")).toBeVisible();
  await expect(items).toHaveText([/60 out of 75/]);
});

test("attempts that cannot be read are an error, not an empty history", async ({
  page,
}) => {
  await signIn(page);
  failure = { path: "/api/v1/me/attempts", how: "refuse" };
  await page.goto("/profile/attempts/0478_s24_qp_11");
  await expect(
    page.getByRole("heading", {
      name: "Your attempts are temporarily unavailable",
    })
  ).toBeVisible();

  failure = null;
  await page.getByRole("button", { name: "Try again" }).click();
  await expect(
    page.getByText("You have not recorded an attempt at this paper yet.")
  ).toBeVisible();
});
