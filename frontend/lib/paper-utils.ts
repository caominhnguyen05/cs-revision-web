export type Program = "a-level" | "igcse";

export type Series = { slug: string; displayName: string };

export const isProgram = (value: string): value is Program =>
  value === "a-level" || value === "igcse";

export const getPaperProgram = (paperId: string): Program | null => {
  if (!/^(0478|9618)_[sw]\d{2}_qp_\d{2}$/.test(paperId)) return null;
  return paperId.startsWith("9618_") ? "a-level" : "igcse";
};

export const paperFiles = (id: string) => ({
  qp: id + ".pdf",
  ms: id.replace("_qp_", "_ms_") + ".pdf",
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

export const getAvailableSeries = (papers: readonly { id: string }[]): Series[] => {
  const series = new Map<string, Series>();
  for (const { id } of papers) {
    const parsed = parseFileName(id);
    if (parsed) {
      series.set(parsed.seriesSlug, {
        slug: parsed.seriesSlug,
        displayName: parsed.displayName,
      });
    }
  }
  return [...series.values()].sort((a, b) => b.displayName.localeCompare(a.displayName));
};

export const getPapersForSeries = <Paper extends { id: string }>(
  papers: readonly Paper[],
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
  const program = getPaperProgram(paperId);
  if (!program) return null;

  const filename = `${paperId}.pdf`;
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
