export type Program = "a-level" | "igcse";

export type Series = { slug: string; displayName: string };

export const isProgram = (value: string): value is Program =>
  value === "a-level" || value === "igcse";

/** Checks only the format: the API knows which papers exist. */
export const isPaperId = (value: unknown): value is string =>
  typeof value === "string" && /^(0478|9618)_[sw]\d{2}_qp_\d{2}$/.test(value);

export const programs: Record<Program, { name: string; code: string }> = {
  "a-level": { name: "A-Level", code: "9618" },
  igcse: { name: "IGCSE", code: "0478" },
};

/** What a student calls a paper. */
export const describePaper = (paperId: string) => {
  const program: Program = paperId.startsWith("9618_") ? "a-level" : "igcse";
  return {
    program,
    number: paperId.split("_")[3], // "12" in "Paper 12"
    series: parseFileName(paperId)?.displayName ?? "",
  };
};

export const paperFiles = (paperId: string) => ({
  qp: `${paperId}.pdf`,
  ms: `${paperId.replace("_qp_", "_ms_")}.pdf`,
});

export const parseFileName = (filename: string) => {
  const parts = filename.split("_");
  if (parts.length < 3) return null;

  const seasonCode = parts[1][0];
  const yearCode = parts[1].substring(1);

  const fullYear = parseInt(`20${yearCode}`);
  const seasonName = seasonCode == "s" ? "May/June" : "Oct/Nov";
  const seriesSlug = `${fullYear}-${seasonCode === "s" ? "mj" : "on"}`; // e.g., 2023-mj

  return {
    fullYear,
    seasonName,
    seriesSlug,
    displayName: `${fullYear} ${seasonName}`,
  };
};

/** Each series once, newest first. */
export const getAvailableSeries = (papers: { id: string }[]): Series[] => {
  const names = new Map<string, string>();
  for (const { id } of papers) {
    const parsed = parseFileName(id);
    if (parsed) names.set(parsed.seriesSlug, parsed.displayName);
  }
  return Array.from(names, ([slug, displayName]) => ({ slug, displayName })).sort(
    (a, b) => b.displayName.localeCompare(a.displayName)
  );
};

export const getPapersForSeries = <Paper extends { id: string }>(
  papers: Paper[],
  seriesSlug: string
) => papers.filter(({ id }) => parseFileName(id)?.seriesSlug === seriesSlug);

export const buildPaperUrl = (
  program: "a-level" | "igcse",
  parsed: ReturnType<typeof parseFileName>,
  filename: string
) => {
  const subjectFolders: Record<string, string> = {
    "a-level":
      "Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)",
    igcse: "Computer-Science-0478",
  };

  const seriesFolder = `${parsed?.fullYear}-${parsed?.seasonName.replace(
    "/",
    "-"
  )}`;

  return `https://pastpapers.co/cie/${
    program === "a-level" ? "A-Level" : "IGCSE"
  }/${subjectFolders[program]}/${seriesFolder}/${filename}`;
};

export const getQuestionPaperUrl = (paperId: string) => {
  if (!isPaperId(paperId)) return null;

  const filename = `${paperId}.pdf`;
  const program = paperId.startsWith("9618_") ? "a-level" : "igcse";
  return buildPaperUrl(program, parseFileName(filename), filename);
};

export const buildThresholdUrl = (
  program: "a-level" | "igcse",
  activeSeriesSlug: string
) => {
  const subjectFolders: Record<string, string> = {
    "a-level":
      "Computer%20Science%20(for%20first%20examination%20in%202021)%20(9618)",
    igcse: "Computer-Science-0478",
  };

  const year = activeSeriesSlug.split("-")[0];
  const seriesCode = activeSeriesSlug.split("-")[1];
  const month = seriesCode === "mj" ? "May-June" : "Oct-Nov";
  const seriesFolder = `${year}-${month}`;

  const programCode = program === "a-level" ? "9618" : "0478";
  const season = seriesCode === "mj" ? "s" : "w";
  const yearShort = year.substring(2);
  const thresholdFileName = `${programCode}_${season}${yearShort}_gt.pdf`;

  return `https://pastpapers.co/cie/${
    program === "a-level" ? "A-Level" : "IGCSE"
  }/${subjectFolders[program]}/${seriesFolder}/${thresholdFileName}`;
};
