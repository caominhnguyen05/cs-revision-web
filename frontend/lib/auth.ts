import { APIError, betterAuth } from "better-auth";
import { nextCookies } from "better-auth/next-js";
import { jwt } from "better-auth/plugins";
import { authPool } from "./auth-db";

const MAX_NAME_LENGTH = 100;
const DAY = 24 * 60 * 60; // seconds

const assertNameLength = (name?: string) => {
  if (name && name.length > MAX_NAME_LENGTH) {
    throw new APIError("BAD_REQUEST", {
      message: `Name must be ${MAX_NAME_LENGTH} characters or fewer.`,
    });
  }
};

export const auth = betterAuth({
  database: authPool,
  emailAndPassword: {
    enabled: true,
  },
  socialProviders: {
    github: {
      clientId: process.env.GITHUB_CLIENT_ID as string,
      clientSecret: process.env.GITHUB_CLIENT_SECRET as string,
    },
    google: {
      clientId: process.env.GOOGLE_CLIENT_ID as string,
      clientSecret: process.env.GOOGLE_CLIENT_SECRET as string,
    },
  },
  // Limits are per IP address. They allow for several students sharing one
  // school network. Counts live in the database because serverless instances
  // do not share memory.
  rateLimit: {
    enabled: true,
    storage: "database",
    customRules: {
      "/sign-in/email": { window: 60, max: 10 },
      "/sign-up/email": { window: 60, max: 5 },
      "/sign-in/social": { window: 60, max: 20 },
    },
  },
  databaseHooks: {
    user: {
      create: {
        before: async (user) => assertNameLength(user.name),
      },
      update: {
        before: async (user) => assertNameLength(user.name),
      },
    },
  },
  // Only server code may create API tokens, with auth.api.getToken.
  disabledPaths: ["/token"],
  plugins: [
    // Tokens for the Spring Boot API, which checks them with the public keys at
    // /api/auth/jwks. Its settings are in backend/src/main/resources/application.yaml.
    jwt({
      disableSettingJwtHeader: true,
      jwks: {
        keyPairConfig: { alg: "ES256" },
        rotationInterval: 90 * DAY,
        gracePeriod: DAY, // old keys only have to outlive the tokens they signed
      },
      jwt: {
        issuer: process.env.BETTER_AUTH_URL,
        audience: "cs-revision-api",
        expirationTime: "5m",
        definePayload: () => ({}), // the user ID is always added as "sub"
      },
    }),
    nextCookies(), // must be last
  ],
});
