"use client";

import ServiceError from "@/components/service-error";

export default function AttemptsError({ reset }: { reset: () => void }) {
  return (
    <ServiceError
      title="Your attempts are temporarily unavailable"
      reset={reset}
    />
  );
}
