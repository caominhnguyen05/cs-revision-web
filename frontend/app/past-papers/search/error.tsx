"use client";

import ServiceError from "@/components/service-error";

export default function PaperSearchError({ reset }: { reset: () => void }) {
  return <ServiceError title="Paper search is temporarily unavailable" reset={reset} />;
}
