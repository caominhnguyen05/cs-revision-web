"use client";

import Link from "next/link";
import { useEffect, useRef, type ComponentProps } from "react";
import { Button } from "@/components/ui/button";

/**
 * A form whose fields always match the URL. After Back or Forward, browsers put
 * back what was typed last, which can belong to a different search.
 */
export function ResettableForm(props: ComponentProps<"form">) {
  const form = useRef<HTMLFormElement>(null);
  useEffect(() => {
    // autoComplete covers pages that load again, this covers pages kept in memory.
    const reset = (event: PageTransitionEvent) => {
      if (event.persisted) form.current?.reset();
    };
    window.addEventListener("pageshow", reset);
    return () => window.removeEventListener("pageshow", reset);
  }, []);
  return <form ref={form} autoComplete="off" {...props} />;
}

/** The link alone changes nothing when the URL has no filters yet. */
export function ClearFilters({ href }: { href: string }) {
  return (
    <Button asChild variant="ghost">
      <Link href={href} onClick={(event) => event.currentTarget.closest("form")?.reset()}>
        Clear filters
      </Link>
    </Button>
  );
}
