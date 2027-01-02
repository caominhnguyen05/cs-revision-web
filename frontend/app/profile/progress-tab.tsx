import { useState } from "react";
import dynamic from "next/dynamic";
import Link from "next/link";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { Skeleton } from "@/components/ui/skeleton";
import {
  formatDate,
  formatPercentage,
  type Trend,
} from "@/lib/attempt-utils";
import { describePaper, programs } from "@/lib/paper-utils";

// The chart library is large, and most visits do not open this tab.
const TrendChart = dynamic(() => import("./trend-chart"), {
  ssr: false,
  loading: () => <Skeleton className="h-64 w-full" />,
});

const keyOf = ({ program, component }: Trend) => `${program}-${component}`;

const nameOf = ({ program, component }: Trend) =>
  `${programs[program].name} (${programs[program].code}), Paper ${component}`;

export default function ProgressTab({ trends }: { trends: Trend[] }) {
  const [selected, setSelected] = useState<string | null>(null);
  const trend = trends.find((item) => keyOf(item) === selected) ?? trends[0];

  return (
    <div className="grid gap-6">
      <div>
        <h1 className="text-3xl font-bold tracking-tight">Progress</h1>
        <p className="text-muted-foreground">
          Your scores in each component, across all exam series.
        </p>
      </div>

      {trend ? (
        <>
          <div className="grid gap-2 sm:max-w-xs">
            <Label htmlFor="component">Component</Label>
            <Select value={keyOf(trend)} onValueChange={setSelected}>
              <SelectTrigger id="component" className="w-full">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                {trends.map((item) => (
                  <SelectItem key={keyOf(item)} value={keyOf(item)}>
                    {nameOf(item)}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          <Card>
            <CardHeader>
              <CardTitle role="heading" aria-level={2}>
                {nameOf(trend)}
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-6">
              {trend.attempts.length > 1 ? (
                <TrendChart attempts={trend.attempts} />
              ) : (
                <NotEnough />
              )}
              <ScoreTable trend={trend} />
            </CardContent>
          </Card>
        </>
      ) : (
        <Card>
          <CardContent>
            <NotEnough />
          </CardContent>
        </Card>
      )}
    </div>
  );
}

function NotEnough() {
  return (
    <p className="text-muted-foreground">
      Record at least two attempts for this component to see a trend.
    </p>
  );
}

function ScoreTable({ trend }: { trend: Trend }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-left text-sm">
        <caption className="sr-only">
          Attempts for {nameOf(trend)}, oldest first
        </caption>
        <thead className="text-muted-foreground">
          <tr className="border-b">
            <th scope="col" className="py-2 pr-4 font-medium">
              Date
            </th>
            <th scope="col" className="py-2 pr-4 font-medium">
              Paper
            </th>
            <th scope="col" className="py-2 text-right font-medium">
              Score
            </th>
          </tr>
        </thead>
        <tbody>
          {trend.attempts.map((attempt) => {
            const { number, series } = describePaper(attempt.paperId);
            return (
              <tr key={attempt.id} className="border-b last:border-0">
                <td className="py-2 pr-4 whitespace-nowrap">
                  {formatDate(attempt.attemptedOn)}
                </td>
                <td className="py-2 pr-4">
                  <Link
                    href={`/profile/attempts/${attempt.paperId}`}
                    prefetch={false}
                    className="underline underline-offset-4"
                  >
                    Paper {number}, {series}
                  </Link>
                </td>
                <td className="py-2 text-right whitespace-nowrap tabular-nums">
                  {attempt.marks}/{attempt.maxMark} (
                  {formatPercentage(attempt.percentage)})
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
