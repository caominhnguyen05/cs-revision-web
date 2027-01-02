import { describe, expect, it } from "vitest";
import {
  formatDate,
  formatPercentage,
  isAttemptId,
  isCalendarDate,
  isMarks,
  localDate,
  readScore,
} from "./attempt-utils";

describe("readScore", () => {
  const read = (marks: string, attemptedOn = "2027-01-02") =>
    readScore({ marks, attemptedOn }, 75, "2027-01-02");

  it.each([
    ["0", 0],
    ["75", 75],
    [" 60 ", 60],
  ])("accepts %j marks", (marks, expected) => {
    expect(read(marks)).toEqual({
      score: { marks: expected, attemptedOn: "2027-01-02" },
    });
  });

  it.each(["", "12.5", "-1", "76", "1e1", "abc", "٣"])(
    "refuses %j marks",
    (marks) => {
      expect(read(marks)).toEqual({
        errors: { marks: "Enter a whole number from 0 to 75." },
      });
    }
  );

  it("refuses a missing date", () => {
    expect(read("60", "")).toEqual({ errors: { attemptedOn: "Enter a date." } });
  });

  it("refuses a date after the student's own today", () => {
    expect(read("60", "2027-01-03")).toEqual({
      errors: { attemptedOn: "The date cannot be in the future." },
    });
  });

  it("reports both mistakes at once", () => {
    expect(read("", "")).toEqual({
      errors: {
        marks: "Enter a whole number from 0 to 75.",
        attemptedOn: "Enter a date.",
      },
    });
  });
});

// Server actions receive anything, not only what the form sends.
describe("checks for server actions", () => {
  it("accepts a UUID and nothing else", () => {
    expect(isAttemptId("0b9f5d1e-8c3a-4f43-9a51-2f6d0c6f3a10")).toBe(true);
    for (const value of ["trends", "../x", "", null, {}, `${"a".repeat(36)}`]) {
      expect(isAttemptId(value)).toBe(false);
    }
  });

  it("accepts whole marks from 0", () => {
    expect([0, 75].every(isMarks)).toBe(true);
    expect([-1, 1.5, NaN, Infinity, 2 ** 31, "5", null].some(isMarks)).toBe(
      false
    );
  });

  it("accepts only dates that exist", () => {
    expect(["2027-01-31", "2024-02-29"].every(isCalendarDate)).toBe(true);
    expect(
      ["2027-02-29", "2027-13-01", "12027-01-01", "2027-1-1", "", null].some(
        isCalendarDate
      )
    ).toBe(false);
  });
});

describe("display", () => {
  it("writes a date without changing the day", () => {
    expect(formatDate("2027-09-01")).toBe("1 Sep 2027");
  });

  it("uses the local calendar, not UTC", () => {
    expect(localDate(new Date(2027, 0, 2, 0, 5))).toBe("2027-01-02");
    expect(localDate(new Date(2027, 0, 2, 23, 55))).toBe("2027-01-02");
  });

  it.each([
    [60, "60%"],
    [(100 * 53) / 75, "70.7%"],
    [0, "0%"],
    [100, "100%"],
  ])("rounds %d to %s", (percentage, text) => {
    expect(formatPercentage(percentage)).toBe(text);
  });
});
