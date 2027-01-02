import { notFound } from "next/navigation";
import {
  buildPaperUrl,
  buildThresholdUrl,
  getAvailableSeries,
  getPapersForSeries,
  isProgram,
  paperFiles,
  parseFileName,
} from "@/lib/paper-utils";
import { getPaperCatalogue } from "@/lib/paper-catalogue";
import { getPaperLists } from "@/lib/progress";
import { getSession } from "@/lib/session";
import type { PaperItem } from "./paper-card";
import PastPapersView from "./past-papers-view";

const getProgress = async () =>
  (await getSession()) ? getPaperLists() : null;

export default async function Page({
  params,
  searchParams,
}: {
  params: Promise<{ program: string }>;
  searchParams: Promise<{ series?: string | string[] }>;
}) {
  const [{ program }, { series }] = await Promise.all([params, searchParams]);
  if (!isProgram(program)) notFound();

  const [catalogue, progress] = await Promise.all([
    getPaperCatalogue(program),
    getProgress(),
  ]);
  const seriesList = getAvailableSeries(catalogue);
  const activeSeries =
    seriesList.find(({ slug }) => slug === series) ?? seriesList[0];

  if (!activeSeries) throw new Error(`No ${program} papers in the catalogue`);

  const papers = getPapersForSeries(catalogue, activeSeries.slug).map(
    ({ id }): PaperItem => {
      const { qp, ms } = paperFiles(id);
      const parsed = parseFileName(qp);
      return {
        id,
        number: id.split("_")[3],
        questionPaperUrl: buildPaperUrl(program, parsed, qp),
        markSchemeUrl: buildPaperUrl(program, parsed, ms),
        status: progress?.completed.includes(id)
          ? "completed"
          : progress?.todo.includes(id)
          ? "todo"
          : null,
        hasAttempts: progress?.attempted.includes(id) ?? false,
      };
    }
  );

  return (
    <PastPapersView
      program={program}
      seriesList={seriesList}
      activeSeries={activeSeries}
      papers={papers}
      thresholdUrl={buildThresholdUrl(program, activeSeries.slug)}
    />
  );
}
