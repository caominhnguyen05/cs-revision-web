import Link from "next/link";
import { Search } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { getPaperSearch } from "@/lib/paper-search";
import type { Paper } from "@/lib/paper-catalogue";
import {
  paperSearchHref,
  parsePaperSearch,
  searchPath,
  type SearchParams,
} from "@/lib/paper-search-params";
import { buildPaperUrl, paperFiles, parseFileName } from "@/lib/paper-utils";
import { ClearFilters, ResettableForm } from "./resettable-form";

export const metadata = { title: "Search past papers | CS Revision Hub" };

const selectFilters = [
  { name: "program", label: "Qualification", options: [["a-level", "A-Level"], ["igcse", "IGCSE"]] },
  { name: "season", label: "Season", options: [["mj", "May/June"], ["on", "October/November"]] },
  { name: "component", label: "Component", options: [["1", "1"], ["2", "2"], ["3", "3"], ["4", "4"]] },
  { name: "variant", label: "Variant", options: [["1", "1"], ["2", "2"], ["3", "3"]] },
] as const;

function SearchForm({ values, error }: ReturnType<typeof parsePaperSearch>) {
  const fieldError = (field: keyof typeof values) => ({
    "aria-invalid": error?.field === field || undefined,
    "aria-describedby": error?.field === field ? "search-error" : undefined,
  });
  return (
    <ResettableForm action={`${searchPath}/submit`} method="get" className="space-y-4 rounded-lg border p-4 sm:p-6">
      <div className="space-y-2">
        <Label htmlFor="q">Paper code or search text</Label>
        <Input id="q" name="q" type="search" defaultValue={values.q}
          placeholder="9618/12 or May June 2024 paper 1" {...fieldError("q")} />
      </div>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
        {selectFilters.map(({ name, label, options }) => {
          const value = values[name] ?? "";
          const selected = options.find(([key]) => key === value)?.[0];
          return (
            <div key={name} className="space-y-2">
              <Label htmlFor={name}>{label}</Label>
              <select id={name} name={name} defaultValue={selected ?? ""}
                className="h-9 w-full rounded-md border border-input bg-background px-2 text-sm focus-visible:outline-ring"
                {...fieldError(name)}>
                <option value="">Any</option>
                {options.map(([key, title]) => <option key={key} value={key}>{title}</option>)}
              </select>
            </div>
          );
        })}
        <div className="space-y-2">
          <Label htmlFor="year">Year</Label>
          <Input id="year" name="year" inputMode="numeric" defaultValue={values.year}
            placeholder="Any year" {...fieldError("year")} />
        </div>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button type="submit"><Search aria-hidden="true" /> Search</Button>
        <ClearFilters href={searchPath} />
      </div>
    </ResettableForm>
  );
}

function PaperResult({ paper }: { paper: Paper }) {
  const { id, program, year, season, component, variant } = paper;
  const { qp, ms } = paperFiles(id);
  const series = parseFileName(qp);
  return (
    <li>
      <Card className="h-full">
        <CardHeader>
          <CardTitle>{program === "a-level" ? "A-Level" : "IGCSE"} Paper {component}{variant}</CardTitle>
          <p className="text-sm text-muted-foreground">{year} {season === "MAY_JUNE" ? "May/June" : "Oct/Nov"}</p>
          <p className="text-sm text-muted-foreground">Component {component} · Variant {variant}</p>
          <p className="break-all font-mono text-xs text-muted-foreground">{id}</p>
        </CardHeader>
        <CardContent className="flex flex-wrap gap-2">
          <Button asChild variant="outline" size="sm">
            <a href={buildPaperUrl(program, series, qp)} aria-label={`Question paper ${id}`}>Question paper</a>
          </Button>
          <Button asChild variant="outline" size="sm">
            <a href={buildPaperUrl(program, series, ms)} aria-label={`Mark scheme ${id}`}>Mark scheme</a>
          </Button>
        </CardContent>
      </Card>
    </li>
  );
}

export default async function SearchPage({ searchParams }: { searchParams: Promise<SearchParams> }) {
  const parsed = parsePaperSearch(await searchParams);
  const { values, error } = parsed;
  const data = error ? undefined : await getPaperSearch(values);
  const pageCount = data ? Math.min(10000, Math.ceil(data.total / data.pageSize)) : 0;
  const pageHref = (page: number) => paperSearchHref({ ...values, page: String(page) });
  return (
    <div className="container mx-auto max-w-5xl space-y-6 px-4 py-8 sm:px-6">
      <header className="space-y-2">
        <Link href="/past-papers" className="text-sm text-primary underline-offset-4 hover:underline">
          Browse by qualification
        </Link>
        <h1 className="text-3xl font-bold">Search past papers</h1>
      </header>
      <SearchForm key={JSON.stringify(parsed)} {...parsed} />
      {error && (
        <Alert variant="destructive">
          <AlertTitle>Check your search</AlertTitle>
          <AlertDescription id="search-error">{error.message}</AlertDescription>
        </Alert>
      )}
      {data && (
        <section aria-labelledby="search-results" className="space-y-4">
          <h2 id="search-results" className="text-xl font-semibold">
            {data.total} {data.total === 1 ? "result" : "results"}
          </h2>
          {data.page > Math.max(1, pageCount) ? (
            <div className="space-y-3">
              <p>This page is outside the available results.</p>
              <Button asChild variant="outline"><Link href={pageHref(1)}>Go to first page</Link></Button>
            </div>
          ) : data.total === 0 ? (
            <p className="text-muted-foreground">No papers match. Try a different search or clear the filters.</p>
          ) : (
            <>
              <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {data.items.map((paper) => <PaperResult key={paper.id} paper={paper} />)}
              </ul>
              <nav aria-label="Search result pages" className="flex flex-wrap items-center gap-3">
                <span className="text-sm">Page {data.page} of {pageCount}</span>
                {data.page > 1 && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={pageHref(data.page - 1)} prefetch={false} rel="prev">Previous page</Link>
                  </Button>
                )}
                {data.page < pageCount && (
                  <Button asChild variant="outline" size="sm">
                    <Link href={pageHref(data.page + 1)} prefetch={false} rel="next">Next page</Link>
                  </Button>
                )}
              </nav>
            </>
          )}
        </section>
      )}
    </div>
  );
}
