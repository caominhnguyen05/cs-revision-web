import { randomInt, randomUUID } from "node:crypto";
import { test as base, expect, type Page } from "@playwright/test";

export const PASSWORD = "correct-horse-battery";

export const newUser = () => ({
  name: "Test Student",
  email: `${randomUUID()}@example.test`,
  password: PASSWORD,
});

// Rate limits are counted per IP address, so each test gets its own.
export const test = base.extend({
  extraHTTPHeaders: async ({}, provide) => {
    const octet = () => randomInt(1, 255);
    await provide({ "X-Forwarded-For": `10.${octet()}.${octet()}.${octet()}` });
  },
});

/** Creates an account through the API and leaves the page signed in. */
export const signUp = async (page: Page, baseURL: string) => {
  const user = newUser();
  const response = await page.request.post("/api/auth/sign-up/email", {
    headers: { Origin: baseURL },
    data: user,
  });
  expect(response.ok()).toBe(true);
  return user;
};

export { expect };
