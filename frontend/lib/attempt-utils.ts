import type { Program } from "./paper-utils";

// What the server and the browser both need. The requests are in lib/attempts.ts.

export type Attempt = {
  id: string;
  paperId: string;
  marks: number;
  maxMark: number;
  percentage: number; // not rounded
  attemptedOn: string; // the student's own date, such as "2027-01-31"
  createdAt: string;
};

/** Newest attempt first. Best and latest are null if there are none. */
export type AttemptHistory = {
  paperId: string;
  maxMark: number;
  items: Attempt[];
  best: Attempt | null;
  latest: Attempt | null;
};

/** One component of one qualification, oldest attempt first. */
export type Trend = {
  program: Program;
  component: number;
  attempts: Attempt[];
};

export type Score = { marks: number; attemptedOn: string };

/**
 * What a change did. "unknown" means that no answer arrived, so it may or may
 * not be saved.
 */
export type ChangeResult =
  | "saved"
  | "invalid"
  | "signed-out"
  | "conflict"
  | "missing"
  | "unknown";

const MAX_INTEGER = 2 ** 31 - 1; // of PostgreSQL

export const isAttemptId = (value: unknown): value is string =>
  typeof value === "string" &&
  /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/.test(value);

/** The API knows the maximum mark of each paper. */
export const isMarks = (value: unknown): value is number =>
  Number.isInteger(value) &&
  (value as number) >= 0 &&
  (value as number) <= MAX_INTEGER;

export const isCalendarDate = (value: unknown): value is string => {
  if (typeof value !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return false;
  }
  const date = new Date(`${value}T00:00:00Z`);
  // February 30 may be read as a day in March.
  return !isNaN(date.getTime()) && date.toISOString().startsWith(value);
};

type ScoreErrors = { marks?: string; attemptedOn?: string };

/** Reads what the student typed. Today is their own date, not the server's. */
export const readScore = (
  input: { marks: string; attemptedOn: string },
  maxMark: number,
  today: string
): { score: Score } | { errors: ScoreErrors } => {
  const errors: ScoreErrors = {};
  const marks = input.marks.trim();

  if (!/^[0-9]+$/.test(marks) || Number(marks) > maxMark) {
    errors.marks = `Enter a whole number from 0 to ${maxMark}.`;
  }
  if (!isCalendarDate(input.attemptedOn)) {
    errors.attemptedOn = "Enter a date.";
  } else if (input.attemptedOn > today) {
    errors.attemptedOn = "The date cannot be in the future.";
  }

  return errors.marks || errors.attemptedOn
    ? { errors }
    : { score: { marks: Number(marks), attemptedOn: input.attemptedOn } };
};

/** The date where this code runs, such as "2027-01-31". */
export const localDate = (now = new Date()) =>
  [
    String(now.getFullYear()).padStart(4, "0"),
    String(now.getMonth() + 1).padStart(2, "0"),
    String(now.getDate()).padStart(2, "0"),
  ].join("-");

const MONTHS = "Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split(" ");

/** Not Intl: Node.js and the browser may shorten a month differently. */
export const formatDate = (date: string) => {
  const [year, month, day] = date.split("-").map(Number);
  return `${day} ${MONTHS[month - 1]} ${year}`;
};

export const formatPercentage = (percentage: number) =>
  `${Math.round(percentage * 10) / 10}%`;
