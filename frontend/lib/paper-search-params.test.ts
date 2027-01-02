import { describe, expect, it } from "vitest";
import fixtures from "../../tests/fixtures/paper-search/cases.json";
import {
  paperSearchHref, parsePaperSearch, submittedPaperSearchHref, type SearchParams,
} from "./paper-search-params";

function decode(query: string) {
  const entries = new URLSearchParams(query);
  const params: SearchParams = {};
  for (const key of entries.keys()) {
    const values = entries.getAll(key);
    params[key] = values.length === 1 ? values[0] : values;
  }
  return params;
}

describe("paper search URLs", () => {
  it.each(fixtures.cases)("validates $name", ({ query, status, expected }) => {
    const parsed = parsePaperSearch(decode(query));
    if (status === 400) {
      expect(parsed.error?.field).toBe(expected.field);
    } else {
      expect(parsed.error).toBeUndefined();
    }
  });

  it("round-trips filters and preserves the paper code in pagination", () => {
    const parsed = parsePaperSearch(decode("q=+9618%2F12+&year=2024&variant=02&fbclid=ignored"));
    expect(paperSearchHref({ ...parsed.values, page: "2" }))
      .toBe("/past-papers/search?q=9618%2F12&year=2024&variant=2&page=2");
    expect(paperSearchHref({ ...parsed.values, page: "1" }))
      .toBe("/past-papers/search?q=9618%2F12&year=2024&variant=2");
  });

  it("removes blank form fields and resets to page one", () => {
    const input = new URLSearchParams("q=+0478_s24_qp_11+&year=&program=igcse&variant=&page=3");
    expect(submittedPaperSearchHref(input))
      .toBe("/past-papers/search?q=0478_s24_qp_11&program=igcse");
  });
});
