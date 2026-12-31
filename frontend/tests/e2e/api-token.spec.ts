import { createPublicKey, verify } from "node:crypto";
import type { Page } from "@playwright/test";
import { auth } from "../../lib/auth";
import { prisma } from "../../lib/prisma";
import { expect, signUp, test } from "./fixtures";

// These tests replace the signing key, so they must not overlap.
test.describe.configure({ mode: "serial" });

type PublicKey = { kid: string; [field: string]: unknown };

/** Creates a token as server code does, from the student's cookies. */
const createToken = async (page: Page) => {
  const cookies = await page.context().cookies();
  const headers = new Headers({
    cookie: cookies.map(({ name, value }) => `${name}=${value}`).join("; "),
  });
  return (await auth.api.getToken({ headers })).token;
};

const publicKeys = async (page: Page): Promise<PublicKey[]> =>
  (await (await page.request.get("/api/auth/jwks")).json()).keys;

const decode = (part: string) =>
  JSON.parse(Buffer.from(part, "base64url").toString());

const isSignedBy = (token: string, key: PublicKey) => {
  const [header, payload, signature] = token.split(".");
  return verify(
    "sha256",
    Buffer.from(`${header}.${payload}`),
    {
      key: createPublicKey({ key, format: "jwk" }),
      dsaEncoding: "ieee-p1363",
    },
    Buffer.from(signature, "base64url")
  );
};

test("a token holds only the user ID and expires after five minutes", async ({
  page,
  baseURL,
}) => {
  const { email } = await signUp(page, baseURL!);
  const user = await prisma.user.findUniqueOrThrow({ where: { email } });

  const token = await createToken(page);
  const [header, payload] = token.split(".").slice(0, 2).map(decode);

  expect(payload).toEqual({
    sub: user.id,
    iss: baseURL,
    aud: "cs-revision-api",
    iat: expect.any(Number),
    exp: payload.iat + 5 * 60,
  });
  expect(Math.abs(payload.iat - Date.now() / 1000)).toBeLessThan(60);

  expect(header.alg).toBe("ES256");
  const key = (await publicKeys(page)).find(({ kid }) => kid === header.kid);
  expect(isSignedBy(token, key!)).toBe(true);
});

test("the browser never receives a token or a private key", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);

  expect((await page.request.get("/api/auth/token")).status()).toBe(404);
  const session = await page.request.get("/api/auth/get-session");
  expect((await session.json()).user).toBeTruthy();
  expect(session.headers()).not.toHaveProperty("set-auth-jwt");

  for (const key of await publicKeys(page)) {
    // "d" is the private part of a key.
    expect(Object.keys(key).sort()).toEqual(
      ["alg", "crv", "kid", "kty", "x", "y"]
    );
  }
});

test("signed-out and expired sessions cannot create a token", async ({
  page,
  baseURL,
}) => {
  await expect(createToken(page)).rejects.toThrow();

  const { email } = await signUp(page, baseURL!);
  await prisma.session.updateMany({
    where: { user: { email } },
    data: { expiresAt: new Date(Date.now() - 1000) },
  });
  await expect(createToken(page)).rejects.toThrow();
});

test("an expired signing key is replaced and still published for a day", async ({
  page,
  baseURL,
}) => {
  await signUp(page, baseURL!);
  const keyIdOf = (token: string) => decode(token.split(".")[0]).kid;
  const oldKey = keyIdOf(await createToken(page));

  const hoursAgo = (hours: number) => new Date(Date.now() - hours * 3_600_000);
  await prisma.jwks.updateMany({ data: { expiresAt: hoursAgo(1) } });
  const newKey = keyIdOf(await createToken(page));
  expect(newKey).not.toBe(oldKey);
  const published = (await publicKeys(page)).map(({ kid }) => kid);
  expect(published).toEqual(expect.arrayContaining([oldKey, newKey]));

  await prisma.jwks.update({
    where: { id: oldKey },
    data: { expiresAt: hoursAgo(25) },
  });
  expect((await publicKeys(page)).map(({ kid }) => kid)).not.toContain(oldKey);

  const stored = await prisma.jwks.findUniqueOrThrow({ where: { id: newKey } });
  expect(stored.privateKey).not.toContain('"d"');
});
