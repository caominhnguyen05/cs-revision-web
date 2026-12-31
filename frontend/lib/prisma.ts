import { PrismaClient } from "@prisma/client";

const globalForPrisma = globalThis as unknown as { prisma?: PrismaClient };

export const prisma = globalForPrisma.prisma ?? new PrismaClient();

// Reuse the client across hot reloads so development does not exhaust connections.
if (process.env.NODE_ENV !== "production") globalForPrisma.prisma = prisma;
