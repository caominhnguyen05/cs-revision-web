import { expect, test } from "./fixtures";

const pages = [
  "/",
  "/books",
  "/syllabus",
  "/revision-notes",
  "/past-papers",
  "/past-papers/a-level",
  "/past-papers/igcse",
  "/auth",
];

for (const path of pages) {
  test(`${path} loads without browser errors`, async ({ page }) => {
    const errors: string[] = [];
    page.on("pageerror", (error) => errors.push(error.message));

    const response = await page.goto(path, { waitUntil: "networkidle" });

    expect(response?.status()).toBe(200);
    await expect(page.getByRole("main").first()).not.toBeEmpty();
    expect(errors).toEqual([]);
  });
}
