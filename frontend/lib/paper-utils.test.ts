import { describe, expect, it } from "vitest";
import {
  buildPaperUrl,
  buildThresholdUrl,
  describePaper,
  getAvailableSeries,
  getPapersForSeries,
  getQuestionPaperUrl,
  isPaperId,
  isProgram,
  paperFiles,
  parseFileName,
} from "./paper-utils";

describe("parseFileName", () => {
  it("reads a May/June paper", () => {
    expect(parseFileName("9618_s24_qp_11.pdf")).toEqual({
      fullYear: 2024,
      seasonName: "May/June",
      seriesSlug: "2024-mj",
      displayName: "2024 May/June",
    });
  });

  it("reads an Oct/Nov paper", () => {
    expect(parseFileName("0478_w17_ms_23.pdf")).toMatchObject({
      fullYear: 2017,
      seriesSlug: "2017-on",
    });
  });

  it("returns null for a name with too few parts", () => {
    expect(parseFileName("notes.pdf")).toBeNull();
  });
});

describe("isProgram", () => {
  it.each(["a-level", "igcse"])("accepts %s", (value) => {
    expect(isProgram(value)).toBe(true);
  });

  it.each(["banana", "", "IGCSE"])("rejects %j", (value) => {
    expect(isProgram(value)).toBe(false);
  });
});

describe("isPaperId", () => {
  it.each(["0478_s24_qp_11", "9618_w23_qp_41"])("accepts %s", (value) => {
    expect(isPaperId(value)).toBe(true);
  });

  it.each([
    "9999_s24_qp_11",
    "0478_s24_ms_11",
    "0478_s24_qp_11.pdf",
    "0478_s24_qp_11/../x",
    "0478_s24_qp_11\n",
    "",
    null,
    undefined,
    {},
    ["0478_s24_qp_11"],
  ])("rejects %j", (value) => {
    expect(isPaperId(value)).toBe(false);
  });
});

describe("paperFiles", () => {
  it("names the question paper and its mark scheme", () => {
    expect(paperFiles("0478_s24_qp_11")).toEqual({
      qp: "0478_s24_qp_11.pdf",
      ms: "0478_s24_ms_11.pdf",
    });
  });
});

describe("describePaper", () => {
  it.each([
    ["9618_w23_qp_41", "a-level", "41", "2023 Oct/Nov"],
    ["0478_s24_qp_11", "igcse", "11", "2024 May/June"],
  ])("describes %s", (id, program, number, series) => {
    expect(describePaper(id)).toEqual({ program, number, series });
  });
});

describe("series", () => {
  const papers = [
    { id: "0478_s23_qp_11" },
    { id: "0478_w24_qp_12" },
    { id: "0478_s24_qp_21" },
    { id: "0478_w24_qp_11" },
  ];

  it("lists each series once, newest first", () => {
    expect(getAvailableSeries(papers)).toEqual([
      { slug: "2024-on", displayName: "2024 Oct/Nov" },
      { slug: "2024-mj", displayName: "2024 May/June" },
      { slug: "2023-mj", displayName: "2023 May/June" },
    ]);
  });

  it("returns the papers of a series in the order they were given", () => {
    expect(getPapersForSeries(papers, "2024-on")).toEqual([
      { id: "0478_w24_qp_12" },
      { id: "0478_w24_qp_11" },
    ]);
  });

  it("returns nothing for an unknown series", () => {
    expect(getPapersForSeries(papers, "1999-mj")).toEqual([]);
  });
});

describe("URLs", () => {
  it("builds a paper URL", () => {
    const file = "0478_s24_qp_11.pdf";

    expect(buildPaperUrl("igcse", parseFileName(file), file)).toBe(
      "https://pastpapers.co/cie/IGCSE/Computer-Science-0478/2024-May-June/0478_s24_qp_11.pdf"
    );
  });

  it.each([
    [
      "0478_w17_qp_23",
      "https://pastpapers.co/cie/IGCSE/Computer-Science-0478/2017-Oct-Nov/0478_w17_qp_23.pdf",
    ],
    [
      "9618_s24_qp_11",
      "https://pastpapers.co/cie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2024-May-June/9618_s24_qp_11.pdf",
    ],
  ])("builds a question paper URL from the ID %s", (id, url) => {
    expect(getQuestionPaperUrl(id)).toBe(url);
  });

  it("has no question paper URL for an unknown ID", () => {
    expect(getQuestionPaperUrl("notes")).toBeNull();
  });

  it("builds a grade threshold URL", () => {
    expect(buildThresholdUrl("a-level", "2023-on")).toBe(
      "https://pastpapers.co/cie/A-Level/Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)/2023-Oct-Nov/9618_w23_gt.pdf"
    );
  });
});
