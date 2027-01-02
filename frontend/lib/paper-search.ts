import "server-only";

import { callApi } from "./api";
import type { Paper } from "./paper-catalogue";
import { paperSearchQuery, type SearchValues } from "./paper-search-params";

export type PaperSearchPage = {
  items: Paper[];
  total: number;
  page: number;
  pageSize: number;
};

export async function getPaperSearch(values: SearchValues): Promise<PaperSearchPage> {
  const query = paperSearchQuery(values);
  const response = await callApi(`/api/v1/papers/search${query.size ? `?${query}` : ""}`, {
    cache: "no-store",
  });
  return response.json();
}
