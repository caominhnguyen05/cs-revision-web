import { APIError, betterAuth } from "better-auth";
import { prismaAdapter } from "better-auth/adapters/prisma";
import { nextCookies } from "better-auth/next-js";
import { prisma } from "./prisma";

const MAX_NAME_LENGTH = 100;

const assertNameLength = (name?: string) => {
  if (name && name.length > MAX_NAME_LENGTH) {
    throw new APIError("BAD_REQUEST", {
      message: `Name must be ${MAX_NAME_LENGTH} characters or fewer.`,
    });
  }
};

export const auth = betterAuth({
  database: prismaAdapter(prisma, { provider: "postgresql" }),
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
  plugins: [nextCookies()],
});
