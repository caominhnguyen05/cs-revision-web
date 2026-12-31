"use client";

import ServiceError from "@/components/service-error";

export default function PastPapersError({ reset }: { reset: () => void }) {
  return (
    <ServiceError title="Past papers are temporarily unavailable" reset={reset} />
  );
}
