import type { Page } from "@playwright/test";
import { setSessionExpiry, sql } from "./database";
import { expect, newUser, signUp, test } from "./fixtures";

type Provider = "github" | "google";
type Profile = { id: string; name: string; email: string; verified: boolean };

/** Signs in through a provider. mock-oauth.mjs answers for the provider. */
const providerSignIn = async (
  page: Page,
  baseURL: string,
  provider: Provider,
  profile: Profile
) => {
  const response = await page.request.post("/api/auth/sign-in/social", {
    headers: { Origin: baseURL },
    data: { provider, callbackURL: "/profile", errorCallbackURL: "/auth" },
  });
  expect(response.ok()).toBe(true);
  const { url } = await response.json();
  const query = new URLSearchParams({
    code: Buffer.from(JSON.stringify(profile)).toString("base64url"),
    state: new URL(url).searchParams.get("state")!,
  });
  await page.goto(`/api/auth/callback/${provider}?${query}`);
};

const newProfile = (email = newUser().email): Profile => ({
  id: String(Math.floor(Math.random() * 1e12)),
  name: "Provider Student",
  email,
  verified: true,
});

const accountsOf = async (email: string) => {
  const accounts = await sql<{ providerId: string }>`
    SELECT "providerId" FROM "account"
    JOIN "user" ON "user"."id" = "userId"
    WHERE "email" = ${email} ORDER BY "providerId"`;
  return accounts.map(({ providerId }) => providerId);
};

for (const provider of ["github", "google"] as const) {
  test(`${provider} creates one account and signs in to it again`, async ({
    page,
    baseURL,
  }) => {
    const profile = newProfile();
    await providerSignIn(page, baseURL!, provider, profile);
    await expect(page).toHaveURL("/profile");
    await expect(
      page.getByRole("heading", { name: profile.name })
    ).toBeVisible();

    await page.context().clearCookies();
    await providerSignIn(page, baseURL!, provider, profile);
    await expect(page).toHaveURL("/profile");
    expect(await accountsOf(profile.email)).toEqual([provider]);
  });

  test(`${provider} links to an existing user only if both emails are verified`, async ({
    page,
    baseURL,
  }) => {
    const { email } = await signUp(page, baseURL!);
    const profile = newProfile(email);

    await page.context().clearCookies();
    await providerSignIn(page, baseURL!, provider, profile);
    await expect(page).toHaveURL(/\/auth\?error=account_not_linked/);
    expect(await accountsOf(email)).toEqual(["credential"]);

    await sql`UPDATE "user" SET "emailVerified" = true WHERE "email" = ${email}`;
    await providerSignIn(page, baseURL!, provider, {
      ...profile,
      verified: false,
    });
    await expect(page).toHaveURL(/\/auth\?error=account_not_linked/);

    await providerSignIn(page, baseURL!, provider, profile);
    await expect(page).toHaveURL("/profile");
    expect(await accountsOf(email)).toEqual(["credential", provider]);
  });
}

test("dates are stored in UTC", async ({ page, baseURL }) => {
  const { email } = await signUp(page, baseURL!);
  // Seconds between each stored date, read as UTC, and the time it should be.
  const [errors] = await sql<Record<string, number>>`
    SELECT
      abs(extract(epoch FROM now() - u."createdAt" AT TIME ZONE 'UTC'))::int AS "userCreated",
      abs(extract(epoch FROM now() - u."updatedAt" AT TIME ZONE 'UTC'))::int AS "userUpdated",
      abs(extract(epoch FROM now() - a."createdAt" AT TIME ZONE 'UTC'))::int AS "accountCreated",
      abs(extract(epoch FROM now() - a."updatedAt" AT TIME ZONE 'UTC'))::int AS "accountUpdated",
      abs(extract(epoch FROM now() - s."createdAt" AT TIME ZONE 'UTC'))::int AS "sessionCreated",
      abs(extract(epoch FROM now() - s."updatedAt" AT TIME ZONE 'UTC'))::int AS "sessionUpdated",
      abs(extract(epoch FROM now() + interval '168 hours'
        - s."expiresAt" AT TIME ZONE 'UTC'))::int AS "sessionExpires"
    FROM "user" u
    JOIN "account" a ON a."userId" = u."id"
    JOIN "session" s ON s."userId" = u."id"
    WHERE u."email" = ${email}`;

  expect(Object.keys(errors)).toHaveLength(7);
  for (const [date, seconds] of Object.entries(errors)) {
    expect(seconds, date).toBeLessThan(60);
  }
});

test("dates are read as UTC", async ({ page, baseURL }) => {
  const { email } = await signUp(page, baseURL!);

  await setSessionExpiry(email, 5);
  await page.goto("/profile");
  await expect(page).toHaveURL("/profile");

  await setSessionExpiry(email, -5);
  await page.goto("/profile");
  await expect(page).toHaveURL("/auth");
});

test("names over 100 characters are refused", async ({ page, baseURL }) => {
  const user = { ...newUser(), name: "x".repeat(101) };
  const response = await page.request.post("/api/auth/sign-up/email", {
    headers: { Origin: baseURL! },
    data: user,
  });

  expect(response.status()).toBe(400);
  const created = await sql`SELECT 1 FROM "user" WHERE "email" = ${user.email}`;
  expect(created).toEqual([]);
});
