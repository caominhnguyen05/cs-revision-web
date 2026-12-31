import "server-only";

import { getPaperProgram, type Program } from "./paper-utils";

type Paper = {
  id: string;
  program: Program;
  year: number;
  season: "MAY_JUNE" | "OCT_NOV";
  component: number;
  variant: number;
};

export async function getPaperCatalogue(program: Program): Promise<Paper[]> {
  const origin = process.env.SPRING_API_URL ?? "http://localhost:8080";
  const url = new URL("/api/v1/papers", origin);
  url.searchParams.set("program", program);
  const response = await fetch(url, {
    next: { revalidate: 300, tags: ["paper-catalogue"] },
    signal: AbortSignal.timeout(5000),
  });

  if (!response.ok) {
    throw new Error(`Paper catalogue returned HTTP ${response.status}`);
  }

  return response.json();
}

export async function isKnownPaperId(paperId: unknown): Promise<boolean> {
  if (typeof paperId !== "string") return false;
  const program = getPaperProgram(paperId);
  if (!program) return false;
  return (await getPaperCatalogue(program)).some((paper) => paper.id === paperId);
}
