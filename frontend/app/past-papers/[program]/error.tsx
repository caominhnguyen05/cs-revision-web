"use client";

import { Button } from "@/components/ui/button";
import { useRouter } from "next/navigation";
import { startTransition } from "react";

export default function PastPapersError({ reset }: { reset: () => void }) {
  const router = useRouter();

  const retry = () => {
    startTransition(() => {
      router.refresh();
      reset();
    });
  };

  return (
    <section className="container mx-auto space-y-4 px-4 py-10">
      <h1 className="text-2xl font-semibold">Past papers are temporarily unavailable</h1>
      <p>If the service is starting up, try again in a moment.</p>
      <Button onClick={retry}>Try again</Button>
    </section>
  );
}
