"use client";

import { CartesianGrid, LabelList, Line, LineChart, XAxis, YAxis } from "recharts";
import {
  ChartContainer,
  ChartTooltip,
  type ChartConfig,
} from "@/components/ui/chart";
import {
  formatDate,
  formatPercentage,
  type Attempt,
} from "@/lib/attempt-utils";
import { describePaper } from "@/lib/paper-utils";

const config = {
  percentage: { label: "Score", color: "#6b21a8" }, // purple-800
} satisfies ChartConfig;

/** One point for each attempt, oldest first. The table below has the same data. */
export default function TrendChart({ attempts }: { attempts: Attempt[] }) {
  const dates = new Map(
    attempts.map(({ id, attemptedOn }) => [id, formatDate(attemptedOn)])
  );

  return (
    <ChartContainer
      config={config}
      className="aspect-auto h-64 w-full"
      role="group"
      aria-label="Scores over time. The table below has the same values."
    >
      <LineChart
        accessibilityLayer
        data={attempts}
        margin={{ top: 20, right: 28, left: 0, bottom: 0 }}
      >
        <CartesianGrid vertical={false} />
        {/* By ID, because several attempts can have the same date. */}
        <XAxis
          dataKey="id"
          tickLine={false}
          tickMargin={8}
          minTickGap={24}
          padding={{ left: 16, right: 16 }}
          tickFormatter={(id) => dates.get(id) ?? ""}
        />
        <YAxis
          domain={[0, 100]}
          ticks={[0, 25, 50, 75, 100]}
          tickFormatter={(value) => `${value}%`}
          tickLine={false}
          axisLine={false}
          width={44}
        />
        <ChartTooltip
          content={({ active, payload }) => {
            const attempt: Attempt | undefined = payload?.[0]?.payload;
            return active && attempt ? <Details attempt={attempt} /> : null;
          }}
        />
        <Line
          dataKey="percentage"
          type="linear"
          stroke="var(--color-percentage)"
          strokeWidth={2}
          dot={{
            r: 5,
            fill: "var(--color-percentage)",
            stroke: "var(--background)",
            strokeWidth: 2,
          }}
          activeDot={{ r: 6 }}
          isAnimationActive={false}
        >
          <LabelList
            dataKey="percentage"
            content={({ x, y, index, value }) =>
              index === attempts.length - 1 ? (
                <text
                  x={Number(x)}
                  y={Number(y) - 12}
                  textAnchor="middle"
                  className="fill-foreground font-medium"
                >
                  {formatPercentage(Number(value))}
                </text>
              ) : null
            }
          />
        </Line>
      </LineChart>
    </ChartContainer>
  );
}

function Details({ attempt }: { attempt: Attempt }) {
  const { number, series } = describePaper(attempt.paperId);
  return (
    <div className="rounded-lg border bg-background px-3 py-2 text-xs shadow-xl">
      <p className="text-sm font-semibold">
        {formatPercentage(attempt.percentage)}
      </p>
      <p>
        {attempt.marks} out of {attempt.maxMark}
      </p>
      <p className="text-muted-foreground">
        Paper {number}, {series}
      </p>
      <p className="text-muted-foreground">{formatDate(attempt.attemptedOn)}</p>
    </div>
  );
}
