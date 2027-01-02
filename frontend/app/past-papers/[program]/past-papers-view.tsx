"use client";

import { useState } from "react";
import Link from "next/link";
import { LineChart, PanelLeftClose, PanelLeftOpen, Search } from "lucide-react";
import { SeriesSidebar } from "@/components/series-sidebar";
import { ThresholdViewer } from "@/components/threshold-viewer";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetTrigger } from "@/components/ui/sheet";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { TooltipProvider } from "@/components/ui/tooltip";
import type { Program, Series } from "@/lib/paper-utils";
import { paperSearchHref } from "@/lib/paper-search-params";
import { cn } from "@/lib/utils";
import { PaperCard, type PaperItem } from "./paper-card";

const paperTabs = {
  "a-level": ["1", "2", "3", "4"],
  igcse: ["1", "2"],
};

export default function PastPapersView({
  program,
  seriesList,
  activeSeries,
  papers,
  thresholdUrl,
}: {
  program: Program;
  seriesList: Series[];
  activeSeries: Series;
  papers: PaperItem[];
  thresholdUrl: string;
}) {
  const [isSidebarOpen, setIsSidebarOpen] = useState(true);
  const [isMobileSheetOpen, setIsMobileSheetOpen] = useState(false);
  const [activeTab, setActiveTab] = useState("all");

  const visiblePapers =
    activeTab === "all"
      ? papers
      : papers.filter((paper) => paper.number.startsWith(activeTab));

  const sidebarContent = (
    <SeriesSidebar
      program={program}
      seriesList={seriesList}
      activeSeriesSlug={activeSeries.slug}
      onSelect={() => setIsMobileSheetOpen(false)}
    />
  );

  return (
    <TooltipProvider>
      <div className="flex h-[calc(100vh-8rem)]">
        {/* Desktop Sidebar (Sliding) */}
        <div
          className={cn(
            "hidden md:block bg-background border-r transition-all duration-300 ease-in-out",
            isSidebarOpen ? "w-64" : "w-0 p-0 border-0"
          )}
        >
          <div className="overflow-hidden h-full">{sidebarContent}</div>
        </div>

        <div className="flex-1 flex flex-col overflow-y-auto">
          <header className="flex items-center gap-4 p-4 sticky top-0 bg-background z-10 border-b">
            {/* Desktop Toggle Button */}
            <Button
              variant="outline"
              size="icon"
              className="hidden md:flex"
              onClick={() => setIsSidebarOpen(!isSidebarOpen)}
            >
              {isSidebarOpen ? (
                <PanelLeftClose className="h-5 w-5" />
              ) : (
                <PanelLeftOpen className="h-5 w-5" />
              )}
              <span className="sr-only">Toggle Sidebar</span>
            </Button>

            {/* Mobile Sheet Trigger */}
            <Sheet open={isMobileSheetOpen} onOpenChange={setIsMobileSheetOpen}>
              <SheetTrigger asChild>
                <Button variant="outline" size="icon" className="md:hidden">
                  <PanelLeftOpen className="h-5 w-5" />
                  <span className="sr-only">Open Series Menu</span>
                </Button>
              </SheetTrigger>
              <SheetContent side="left" className="p-0 w-72">
                {sidebarContent}
              </SheetContent>
            </Sheet>

            {/* Page Title */}
            <h1 className="text-xl font-bold truncate flex items-center gap-2">
              {program === "a-level" ? "A-Level" : "IGCSE"}
              <Badge
                className={cn(
                  "font-medium px-3 py-1 text-base rounded-lg",
                  program === "a-level"
                    ? "bg-green-100 text-green-800"
                    : "bg-orange-100 text-orange-800"
                )}
              >
                {activeSeries.displayName}
              </Badge>
            </h1>
            <Button asChild variant="outline" size="sm" className="ml-auto">
              <Link href={paperSearchHref({ program })} prefetch={false}>
                <Search aria-hidden="true" />
                <span className="sr-only sm:not-sr-only">Search past papers</span>
              </Link>
            </Button>
          </header>

          {/* Paper List */}
          <main className="p-4 md:p-6">
            <Tabs
              value={activeTab}
              onValueChange={setActiveTab}
              className="w-full"
            >
              <div className="flex justify-start lg:justify-center w-full overflow-x-auto pb-2">
                <TabsList className="flex w-fit sm:w-auto sm:inline-flex justify-start md:justify-center mb-6 bg-neutral-100 gap-1 sm:gap-2 mx-auto md:h-10">
                  <TabsTrigger value="all" className="flex-shrink-0 md:px-4">
                    All Papers
                  </TabsTrigger>
                  {paperTabs[program].map((number) => (
                    <TabsTrigger
                      key={number}
                      value={number}
                      className="flex-shrink-0 md:px-4"
                    >
                      Paper {number}
                    </TabsTrigger>
                  ))}
                  <TabsTrigger value="gt" className="flex-shrink-0 md:px-4">
                    <LineChart className="mr-2 h-4 w-4" />
                    Grade Thresholds
                  </TabsTrigger>
                </TabsList>
              </div>

              <TabsContent value={activeTab}>
                {activeTab === "gt" ? (
                  <ThresholdViewer
                    pdfUrl={thresholdUrl}
                    seriesSlug={activeSeries.slug}
                  />
                ) : (
                  <div className="grid gap-4 grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                    {visiblePapers.map((paper) => (
                      <PaperCard key={paper.id} paper={paper} />
                    ))}
                  </div>
                )}
              </TabsContent>
            </Tabs>
          </main>
        </div>
      </div>
    </TooltipProvider>
  );
}
