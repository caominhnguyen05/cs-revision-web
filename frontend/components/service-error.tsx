"use client";

import { Button } from "@/components/ui/button";
import { useRouter } from "next/navigation";
import { startTransition } from "react";

/** For error.tsx files of pages that need the API. */
export default function ServiceError({
  title,
  reset,
}: {
  title: string;
  reset: () => void;
}) {
  const router = useRouter();

  // Ask the server for the page again, then leave the error state.
  const retry = () =>
    startTransition(() => {
      router.refresh();
      reset();
    });

  return (
    <section className="container mx-auto space-y-4 px-4 py-10">
      <h1 className="text-2xl font-semibold">{title}</h1>
      <p>The service may be starting up. Please try again in a moment.</p>
      <Button onClick={retry}>Try again</Button>
    </section>
  );
}
