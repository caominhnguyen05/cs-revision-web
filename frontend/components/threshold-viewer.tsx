"use client";

import { Loader2 } from "lucide-react";
import { useState } from "react";

interface ThresholdViewerProps {
  pdfUrl: string;
  seriesSlug: string;
}

export function ThresholdViewer({ pdfUrl, seriesSlug }: ThresholdViewerProps) {
  const [isLoading, setIsLoading] = useState(true);

  return (
    <div className="relative w-full h-[75vh] rounded-md overflow-hidden border bg-muted">
      {isLoading && (
        <div className="absolute inset-0 flex flex-col items-center justify-center bg-background/80 backdrop-blur-sm z-10">
          <Loader2 className="h-8 w-8 animate-spin text-primary" />
          <p className="mt-4 text-muted-foreground">Loading PDF...</p>
        </div>
      )}

      <iframe
        src={pdfUrl}
        onLoad={() => setIsLoading(false)}
        className="w-full h-full border-0"
        title={`Grade Threshold for ${seriesSlug}`}
      />
    </div>
  );
}
