import { isProgram } from "./paper-utils";

export const searchPath = "/past-papers/search";
export const searchFields = [
  "q", "program", "year", "season", "component", "variant", "page",
] as const;

type Field = (typeof searchFields)[number];
export type SearchValues = Partial<Record<Field, string>>;
export type SearchParams = Record<string, string | string[] | undefined>;

const trimQuery = (value: string) =>
  value.replace(/^\p{White_Space}+|\p{White_Space}+$/gu, "");

const within = (value: string, min: number, max: number) =>
  value.length > 0 && !/[^0-9]/.test(value) &&
  Number(value) >= min && Number(value) <= max;

const invalidMessage = (field: Field, value: string, values: SearchValues) => {
  switch (field) {
    case "q":
      if ([...value].length > 100) return "Use at most 100 characters in the search.";
      return value.includes("\0") ? "Remove the hidden character from the search." : undefined;
    case "program":
      return !isProgram(value) ? "Choose A-Level or IGCSE." : undefined;
    case "year":
      return value.length !== 4 || !within(value, 2000, 2099)
        ? "Enter a four-digit year from 2000 to 2099." : undefined;
    case "season":
      return value !== "mj" && value !== "on"
        ? "Choose May/June or October/November." : undefined;
    case "component":
      return !within(value, 1, values.program === "igcse" ? 2 : 4)
        ? values.program === "igcse"
          ? "Choose component 1 or 2 for IGCSE."
          : "Choose a component from 1 to 4."
        : undefined;
    case "variant":
      return !within(value, 1, 3) ? "Choose a variant from 1 to 3." : undefined;
    case "page":
      return !within(value, 1, 10000) ? "Choose a page from 1 to 10000." : undefined;
  }
};

export function parsePaperSearch(params: SearchParams) {
  const values: SearchValues = {};
  let error: { field: Field; message: string } | undefined;
  for (const field of searchFields) {
    const raw = params[field];
    if (raw === undefined) continue;
    const value = Array.isArray(raw) ? (raw[0] ?? "") : raw;
    const label = field === "q" ? "search text" : field;
    const message = Array.isArray(raw)
      ? `Use one value for the ${label}.`
      : invalidMessage(field, value, values);
    if (message && !error) error = { field, message };
    if (field === "q") {
      values[field] = trimQuery(value);
    } else if (!message && (field === "component" || field === "variant" || field === "page")) {
      values[field] = String(Number(value));
    } else {
      values[field] = value;
    }
  }
  return { values, error };
}

export function paperSearchQuery(values: SearchValues) {
  const query = new URLSearchParams();
  for (const field of searchFields) {
    const value = values[field];
    if (!value || (field === "page" && Number(value) === 1)) continue;
    query.set(field, value);
  }
  return query;
}

const searchHref = (query: URLSearchParams) =>
  query.size ? `${searchPath}?${query}` : searchPath;

export const paperSearchHref = (values: SearchValues) =>
  searchHref(paperSearchQuery(values));

/** Native GET submits blank controls. Remove those blanks and reset pagination. */
export function submittedPaperSearchHref(input: URLSearchParams) {
  const query = new URLSearchParams();
  for (const field of searchFields) {
    if (field === "page") continue;
    const entries = input.getAll(field);
    for (const entry of entries) {
      // Preserve repeated or oversized inputs so the results page can explain the error.
      if (entries.length > 1 || (field === "q" && [...entry].length > 100)) {
        query.append(field, entry);
      } else {
        const value = field === "q" ? trimQuery(entry) : entry;
        if (value) query.set(field, value);
      }
    }
  }
  return searchHref(query);
}
