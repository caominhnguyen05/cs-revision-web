import type { Page } from "@playwright/test";
import { expect, newUser, PASSWORD, signUp, test } from "./fixtures";

const PAPER = "0478_s24_qp_11";
const ATTEMPTS = `/profile/attempts/${PAPER}`;
const SIGN_IN = `/auth?paper=${PAPER}`;

const signIn = async (page: Page, email: string) => {
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill(PASSWORD);
  await page.locator("form").getByRole("button", { name: "Sign In" }).click();
};

test("a new student returns to the paper after signing up", async ({ page }) => {
  const user = newUser();
  await page.goto("/past-papers/igcse?series=2024-mj");
  await page
    .locator('[data-slot="card"]')
    .filter({ hasText: "Paper 11" })
    .getByRole("link", { name: "Record attempt" })
    .click();
  await expect(page).toHaveURL(SIGN_IN);

  await page.getByRole("button", { name: "Sign up" }).click();
  await page.getByLabel("Full Name").fill(user.name);
  await page.getByLabel("Email").fill(user.email);
  await page.getByLabel("Password").fill(user.password);
  await page.getByRole("button", { name: "Create Account" }).click();

  await expect(page).toHaveURL(ATTEMPTS);
  await expect(page.getByRole("heading", { level: 1 })).toHaveText("Paper 11");

  // Going back skips the sign-in page.
  await page.goBack();
  await expect(page).toHaveURL("/past-papers/igcse?series=2024-mj");
});

for (const [provider, name, host] of [
  ["github", "GitHub", "github.com"],
  ["google", "Google", "accounts.google.com"],
]) {
  test(`a student returns to the paper after signing in with ${name}`, async ({
    page,
    baseURL,
  }) => {
    // Answers for the provider's own page. mock-oauth.mjs answers the server.
    await page.route(`https://${host}/**`, (route) => {
      const profile = {
        id: newUser().email,
        name: "Provider Student",
        email: newUser().email,
        verified: true,
      };
      const query = new URLSearchParams({
        code: Buffer.from(JSON.stringify(profile)).toString("base64url"),
        state: new URL(route.request().url()).searchParams.get("state")!,
      });
      return route.fulfill({
        status: 302,
        headers: {
          Location: `${baseURL}/api/auth/callback/${provider}?${query}`,
        },
      });
    });

    await page.goto(ATTEMPTS);
    await expect(page).toHaveURL(SIGN_IN);
    await page.getByRole("button", { name }).click();
    await expect(page).toHaveURL(ATTEMPTS);
  });
}

test("a signed-in student skips the sign-in page", async ({ page, baseURL }) => {
  await signUp(page, baseURL!);
  await page.goto(SIGN_IN);
  await expect(page).toHaveURL(ATTEMPTS);

  await page.goto("/auth");
  await expect(page).toHaveURL("/profile");
});

test("the sign-in address cannot send a student anywhere else", async ({
  page,
  baseURL,
}) => {
  const { email } = await signUp(page, baseURL!);
  for (const query of [
    "paper=https://example.com",
    "paper=//example.com",
    `paper=${PAPER}/../../../books`,
    `paper=${PAPER}&paper=${PAPER}`, // arrives as a list
  ]) {
    await page.context().clearCookies();
    await page.goto(`/auth?${query}`);
    await signIn(page, email);
    await expect(page, query).toHaveURL("/");
  }
});
