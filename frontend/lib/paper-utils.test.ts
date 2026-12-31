import { describe, expect, it } from "vitest";
import {
  buildPaperUrl,
  buildThresholdUrl,
  getAvailableSeries,
  getPapersForSeries,
  getQuestionPaperUrl,
  getPaperProgram,
  isProgram,
  paperFiles,
  parseFileName,
} from "./paper-utils";
import papersData from "./papers-data";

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

describe("getPaperProgram", () => {
  it("reads the program of either paper format", () => {
    expect(getPaperProgram("0478_s24_qp_11")).toBe("igcse");
    expect(getPaperProgram("9618_s24_qp_11")).toBe("a-level");
  });

  it.each([
    "0478_s24_ms_11",
    "0478_s24_qp_11.pdf",
    "",
  ])("rejects %j", (value) => {
    expect(getPaperProgram(value)).toBeNull();
  });
});

describe("series", () => {
  const papersFor = (program: string) => papersData.papers
    .filter((paper) => paper.program === program)
    .map((paper) => ({ id: paper.qp.replace(".pdf", "") }));

  it.each(["a-level", "igcse"] as const)(
    "lists each %s series once, newest year first",
    (program) => {
      const series = getAvailableSeries(papersFor(program));
      const slugs = series.map((s) => s.slug);
      const years = slugs.map((slug) => Number(slug.split("-")[0]));

      expect(new Set(slugs).size).toBe(slugs.length);
      expect(years).toEqual([...years].sort((a, b) => b - a));
    }
  );

  it("returns only papers from the requested program and series", () => {
    const papers = getPapersForSeries(papersFor("igcse"), "2024-mj");

    expect(papers).toHaveLength(6);
    expect(papers.every((p) => p.id.startsWith("0478_s24_qp_"))).toBe(true);
  });

  it("returns nothing for an unknown series", () => {
    expect(getPapersForSeries(papersFor("igcse"), "1999-mj")).toEqual([]);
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

describe("paper catalogue", () => {
  it("has unique question papers", () => {
    const files = papersData.papers.map((p) => p.qp);
    expect(new Set(files).size).toBe(files.length);
  });

  it("pairs each question paper with its own mark scheme and program", () => {
    for (const { program, qp, ms } of papersData.papers) {
      expect(paperFiles(qp.replace(".pdf", ""))).toEqual({ qp, ms });
      expect(qp.startsWith(program === "a-level" ? "9618_" : "0478_")).toBe(
        true
      );
    }
  });
});
