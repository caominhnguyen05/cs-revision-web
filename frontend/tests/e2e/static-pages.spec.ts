import { expect, signUp, test } from "./fixtures";

const publicPages = [
  "/",
  "/books",
  "/syllabus",
  "/revision-notes",
  "/past-papers",
];

for (const path of publicPages) {
  test(`${path} is cached and the same for everyone`, async ({
    page,
    baseURL,
  }) => {
    const signedOut = await page.request.get(path);
    expect(signedOut.headers()["cache-control"]).toContain("s-maxage");

    const user = await signUp(page, baseURL!);
    const signedIn = await page.request.get(path);
    const html = await signedIn.text();
    expect(html).toBe(await signedOut.text());
    expect(html).not.toContain(user.email);
  });
}

for (const path of ["/profile", "/auth", "/past-papers/igcse"]) {
  test(`${path} is never cached`, async ({ page, baseURL }) => {
    await signUp(page, baseURL!);
    const response = await page.request.get(path, { maxRedirects: 0 });
    expect(response.headers()["cache-control"]).toContain("no-store");
  });
}

test("the account button does not move the navigation bar", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  let release = () => {};
  const held = new Promise<void>((resolve) => (release = resolve));
  await page.route("**/api/auth/get-session", async (route) => {
    await held;
    await route.continue();
  });

  await page.goto("/books");
  const link = page.getByRole("link", { name: "Books", exact: true });
  const account = page.getByRole("link", { name: /My Profile|Sign In/ });
  await expect(account).toHaveCount(0);
  const before = await link.boundingBox();

  release();
  await expect(account).toHaveText("My Profile");
  expect(await link.boundingBox()).toEqual(before);
});
