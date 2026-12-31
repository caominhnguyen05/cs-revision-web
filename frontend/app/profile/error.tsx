"use client";

import ServiceError from "@/components/service-error";

export default function ProfileError({ reset }: { reset: () => void }) {
  return (
    <ServiceError title="Your profile is temporarily unavailable" reset={reset} />
  );
}
