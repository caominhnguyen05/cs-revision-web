import { notFound } from "next/navigation";
import {
  buildPaperUrl,
  buildThresholdUrl,
  getAvailableSeries,
  getPapersForSeries,
  isProgram,
  parseFileName,
} from "@/lib/paper-utils";
import { getPaperLists } from "@/lib/progress";
import { getSession } from "@/lib/session";
import type { PaperItem } from "./paper-card";
import PastPapersView from "./past-papers-view";

export default async function Page({
  params,
  searchParams,
}: {
  params: Promise<{ program: string }>;
  searchParams: Promise<{ series?: string | string[] }>;
}) {
  const [{ program }, { series }] = await Promise.all([params, searchParams]);
  if (!isProgram(program)) notFound();

  const seriesList = getAvailableSeries(program);
  const activeSeries =
    seriesList.find(({ slug }) => slug === series) ?? seriesList[0];

  const session = await getSession();
  const progress = session ? await getPaperLists(session.user.id) : null;

  const papers = getPapersForSeries(program, activeSeries.slug).map(
    ({ qp, ms }): PaperItem => {
      const id = qp.replace(".pdf", "");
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
