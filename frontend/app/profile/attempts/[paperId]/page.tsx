import Link from "next/link";
import { notFound, redirect } from "next/navigation";
import { ArrowLeft, CheckSquare, FileText } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import {
  formatDate,
  formatPercentage,
  type Attempt,
} from "@/lib/attempt-utils";
import { getAttemptHistory } from "@/lib/attempts";
import {
  buildPaperUrl,
  describePaper,
  isPaperId,
  paperFiles,
  parseFileName,
  programs,
} from "@/lib/paper-utils";
import { getSession } from "@/lib/session";
import AttemptList from "./attempt-list";
import RecordAttempt from "./record-attempt";

export const metadata = { title: "Attempts | CS Revision Hub" };

export default async function AttemptsPage({
  params,
}: {
  params: Promise<{ paperId: string }>;
}) {
  const { paperId } = await params;
  if (!isPaperId(paperId)) notFound();
  if (!(await getSession())) redirect(`/auth?paper=${paperId}`);

  const history = await getAttemptHistory(paperId);
  if (!history) notFound();

  const { program, number, series } = describePaper(paperId);
  const { name, code } = programs[program];
  const { qp, ms } = paperFiles(paperId);
  const parsed = parseFileName(paperId);

  return (
    <div className="container mx-auto max-w-3xl space-y-6 px-4 py-8">
      <Button asChild variant="link" className="h-auto p-0 has-[>svg]:px-0">
        <Link href="/profile?tab=completed">
          <ArrowLeft /> Completed papers
        </Link>
      </Button>

      <header className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">Paper {number}</h1>
          <p className="text-muted-foreground">
            {name} Computer Science ({code}), {series}, {history.maxMark} marks
          </p>
        </div>
        <div className="flex gap-2">
          <Button asChild variant="outline" size="sm">
            <a
              href={buildPaperUrl(program, parsed, qp)}
              target="_blank"
              rel="noopener noreferrer"
            >
              <FileText /> Question paper
            </a>
          </Button>
          <Button asChild variant="outline" size="sm">
            <a
              href={buildPaperUrl(program, parsed, ms)}
              target="_blank"
              rel="noopener noreferrer"
            >
              <CheckSquare /> Mark scheme
            </a>
          </Button>
        </div>
      </header>

      <Card>
        <CardHeader>
          <CardTitle role="heading" aria-level={2}>
            Record an attempt
          </CardTitle>
        </CardHeader>
        <CardContent>
          <RecordAttempt paperId={paperId} maxMark={history.maxMark} />
        </CardContent>
      </Card>

      {history.best && history.latest && (
        <dl className="grid gap-4 sm:grid-cols-2">
          <Summary label="Best" attempt={history.best} />
          <Summary label="Latest" attempt={history.latest} />
        </dl>
      )}

      <AttemptList attempts={history.items} />
    </div>
  );
}

function Summary({ label, attempt }: { label: string; attempt: Attempt }) {
  return (
    <div className="rounded-xl border p-4">
      <dt className="text-sm text-muted-foreground">{label}</dt>
      <dd>
        <span className="text-3xl font-semibold">
          {formatPercentage(attempt.percentage)}
        </span>{" "}
        <span className="text-sm text-muted-foreground">
          {attempt.marks} out of {attempt.maxMark}, {formatDate(attempt.attemptedOn)}
        </span>
      </dd>
    </div>
  );
}
