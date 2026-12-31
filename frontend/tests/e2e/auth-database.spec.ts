import type { Page } from "@playwright/test";
import { prisma } from "../../lib/prisma";
import { expect, newUser, signUp, test } from "./fixtures";

const MINUTE = 60_000;
const DAY = 24 * 60 * MINUTE;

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
  const user = await prisma.user.findUniqueOrThrow({
    where: { email },
    include: { accounts: { orderBy: { providerId: "asc" } } },
  });
  return user.accounts.map((account) => account.providerId);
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

    await prisma.user.update({
      where: { email },
      data: { emailVerified: true },
    });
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
  // Prisma always reads these columns as UTC.
  const user = await prisma.user.findUniqueOrThrow({
    where: { email },
    include: { sessions: true, accounts: true },
  });
  const [session] = user.sessions;
  const now = Date.now();

  for (const row of [user, session, user.accounts[0]]) {
    expect(Math.abs(now - row.createdAt.getTime())).toBeLessThan(MINUTE);
    expect(Math.abs(now - row.updatedAt.getTime())).toBeLessThan(MINUTE);
  }
  const lifetime = session.expiresAt.getTime() - now;
  expect(Math.abs(lifetime - 7 * DAY)).toBeLessThan(MINUTE);
});

test("dates are read as UTC", async ({ page, baseURL }) => {
  const { email } = await signUp(page, baseURL!);
  const setExpiry = (offset: number) =>
    prisma.session.updateMany({
      where: { user: { email } },
      data: { expiresAt: new Date(Date.now() + offset) },
    });

  await setExpiry(5 * MINUTE);
  await page.goto("/profile");
  await expect(page).toHaveURL("/profile");

  await setExpiry(-5 * MINUTE);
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
  expect(await prisma.user.count({ where: { email: user.email } })).toBe(0);
});
