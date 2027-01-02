import type { Page } from "@playwright/test";
import { expect, test } from "./fixtures";

test("searches the public catalogue and links to both documents", async ({ page }) => {
  await page.goto("/past-papers");
  await page.getByRole("link", { name: "Search past papers" }).click();
  await page.getByLabel("Paper code or search text").fill("0478_s24_qp_11");
  await page.getByRole("button", { name: "Search", exact: true }).click();
  await expect(page).toHaveURL(/\/past-papers\/search\?q=0478_s24_qp_11$/);
  await expect(page.getByRole("heading", { name: "1 result" })).toBeVisible();
  await expect(page.getByRole("link", { name: "Question paper 0478_s24_qp_11" }))
    .toHaveAttribute("href", /\/0478_s24_qp_11\.pdf$/);
  await expect(page.getByRole("link", { name: "Mark scheme 0478_s24_qp_11" }))
    .toHaveAttribute("href", /\/0478_s24_ms_11\.pdf$/);
});

test("keeps pagination and filters shareable and distinguishes invalid and missing pages", async ({ page }) => {
  await page.goto("/past-papers/search?program=a-level&component=1&fbclid=ignored");
  await expect(page.getByLabel("Qualification")).toHaveValue("a-level");
  await page.getByRole("link", { name: "Next page" }).click();
  await expect(page).toHaveURL(/program=a-level&component=1&page=2$/);
  await expect(page.getByText(/^Page 2 of /)).toBeVisible();
  await page.goBack();
  await expect(page.getByText(/^Page 1 of /)).toBeVisible();
  await page.goForward();
  await expect(page.getByText(/^Page 2 of /)).toBeVisible();
  await page.goto("/past-papers/search?program=a-level&page=10000");
  await page.getByRole("link", { name: "Go to first page" }).click();
  await expect(page).toHaveURL(/\/past-papers\/search\?program=a-level$/);
  await page.goto("/past-papers/search?year=&program=igcse");
  await expect(page.getByRole("alert").filter({ hasText: "Check your search" }))
    .toContainText("Enter a four-digit year");
});

test.describe("without JavaScript", () => {
  test.use({ javaScriptEnabled: false });
  test("the GET form submits and keeps only selected filters", async ({ page }) => {
    await page.goto("/past-papers/search");
    await page.getByLabel("Paper code or search text").fill("May June 2024 paper 1");
    await page.getByLabel("Qualification").selectOption("igcse");
    await page.getByRole("button", { name: "Search", exact: true }).click();
    await expect(page).toHaveURL(/q=May\+June\+2024\+paper\+1&program=igcse$/);
    await expect(page.getByRole("heading", { name: "3 results" })).toBeVisible();
  });
});

const searchText = (page: Page) => page.getByLabel("Paper code or search text");
const qualification = (page: Page) => page.getByLabel("Qualification");

test("going back shows the earlier search in the form and the results", async ({ page }) => {
  await page.goto("/past-papers/search?q=0478_s24_qp_11&program=igcse");
  await searchText(page).fill("9618_s24_qp_12");
  await qualification(page).selectOption("a-level");
  await page.getByRole("button", { name: "Search", exact: true }).click();
  await expect(page.getByRole("link", { name: "Question paper 9618_s24_qp_12" })).toBeVisible();

  await page.goBack();
  await expect(page.getByRole("link", { name: "Question paper 0478_s24_qp_11" })).toBeVisible();
  // Browsers restore what was typed when the page loads, and React hydrates after that.
  await page.waitForLoadState("networkidle");
  await expect(searchText(page)).toHaveValue("0478_s24_qp_11");
  await expect(qualification(page)).toHaveValue("igcse");

  await page.goForward();
  await expect(page.getByRole("link", { name: "Question paper 9618_s24_qp_12" })).toBeVisible();
  await expect(searchText(page)).toHaveValue("9618_s24_qp_12");
  await expect(qualification(page)).toHaveValue("a-level");
});

test("a page kept in memory drops text that was not searched", async ({ page }) => {
  await page.goto("/past-papers/search?q=0478_s24_qp_11");
  await page.waitForLoadState("networkidle");
  await searchText(page).fill("not searched");
  // Playwright turns off the browser's back/forward cache, so send its event.
  await page.evaluate(() =>
    window.dispatchEvent(new PageTransitionEvent("pageshow", { persisted: true })));
  await expect(searchText(page)).toHaveValue("0478_s24_qp_11");
});

for (const query of ["", "?q=0478_s24_qp_11&program=igcse"]) {
  test(`clear filters empties the form on /search${query}`, async ({ page }) => {
    await page.goto(`/past-papers/search${query}`);
    await page.waitForLoadState("networkidle");
    await searchText(page).fill("not searched");
    await qualification(page).selectOption("a-level");
    await page.getByRole("link", { name: "Clear filters" }).click();
    await expect(page).toHaveURL(/\/past-papers\/search$/);
    await expect(searchText(page)).toHaveValue("");
    await expect(qualification(page)).toHaveValue("");
  });
}

test("text that cannot be searched is explained, not shown as an outage", async ({ page }) => {
  await page.goto("/past-papers/search?q=a%00b");
  await expect(page.getByRole("alert").filter({ hasText: "Check your search" }))
    .toContainText("hidden character");
});
