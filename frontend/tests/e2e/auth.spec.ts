import { expect, newUser, PASSWORD, signUp, test } from "./fixtures";

test("a new user can sign up and sign out", async ({ page }) => {
  const user = newUser();

  await page.goto("/auth");
  await page.getByRole("button", { name: "Sign up" }).click();
  await page.getByLabel("Full Name").fill(user.name);
  await page.getByLabel("Email").fill(user.email);
  await page.getByLabel("Password").fill(user.password);
  await page.getByRole("button", { name: "Create Account" }).click();

  await page.getByRole("link", { name: "My Profile" }).click();
  await expect(page.getByRole("heading", { name: user.name })).toBeVisible();

  await page.getByRole("button", { name: user.email }).click();
  // Only actions that work: there is no account settings page yet.
  await expect(page.getByRole("menuitem")).toHaveText(["Sign Out"]);
  await page.getByRole("menuitem", { name: "Sign Out" }).click();
  await expect(page).toHaveURL("/auth");
  await expect(page.getByRole("link", { name: "Sign In" })).toBeVisible();

  await page.goto("/profile");
  await expect(page).toHaveURL("/auth");
});

test("an existing user can sign in", async ({ page, baseURL }) => {
  const user = await signUp(page, baseURL!);
  await page.context().clearCookies();

  await page.goto("/auth");
  await page.getByLabel("Email").fill(user.email);
  await page.getByLabel("Password").fill(PASSWORD);
  // Resetting a password is not possible yet, so nothing offers it.
  await expect(page.locator("form").getByRole("button")).toHaveText(["Sign In"]);
  await page.locator("form").getByRole("button", { name: "Sign In" }).click();

  await expect(page.getByRole("link", { name: "My Profile" })).toBeVisible();
});

test("wrong passwords show an error and are then rate limited", async ({
  page,
  baseURL,
}) => {
  const { email } = newUser();
  await page.goto("/auth");
  await page.getByLabel("Email").fill(email);
  await page.getByLabel("Password").fill("wrong-password");
  const submit = page.locator("form").getByRole("button", { name: "Sign In" });

  await submit.click();
  await expect(page.getByText("Invalid email or password")).toBeVisible();

  // The limit is 10 attempts per minute; the form has used one.
  for (let i = 0; i < 9; i++) {
    const response = await page.request.post("/api/auth/sign-in/email", {
      headers: { Origin: baseURL! },
      data: { email, password: "wrong-password" },
    });
    expect(response.status()).toBe(401);
  }

  await submit.click();
  await expect(page.getByText("Too many attempts")).toBeVisible();
});

test("the session token is not included in page HTML", async ({
  page,
  baseURL,
}) => {
  const user = await signUp(page, baseURL!);
  const cookies = await page.context().cookies();
  const cookie = cookies.find((c) => c.name.endsWith("session_token"))!;
  expect(cookie.httpOnly).toBe(true);
  const token = decodeURIComponent(cookie.value).split(".")[0];

  for (const path of ["/", "/profile", "/past-papers/igcse"]) {
    const html = await (await page.request.get(path)).text();
    expect(html, path).not.toContain(token);
    // Shows that the profile page really was rendered for this user.
    if (path === "/profile") expect(html).toContain(user.email);
  }
});
