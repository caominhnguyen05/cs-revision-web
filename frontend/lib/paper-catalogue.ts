import "server-only";

import { callApi } from "./api";
import type { Program } from "./paper-utils";

export type Paper = {
  id: string;
  program: Program;
  year: number;
  season: "MAY_JUNE" | "OCT_NOV";
  component: number;
  variant: number;
  maxMark: number;
};

/** The same for everyone, so it is cached. New papers appear within 5 minutes. */
export const getPaperCatalogue = async (program: Program): Promise<Paper[]> => {
  const response = await callApi(`/api/v1/papers?program=${program}`, {
    next: { revalidate: 300 },
  });
  return response.json();
};
