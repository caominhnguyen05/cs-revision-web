import Link from "next/link";
import { History, NotebookPen } from "lucide-react";
import { Button } from "@/components/ui/button";

/** Opens the page where a student records attempts at a paper and sees them. */
export default function AttemptsLink({
  paperId,
  hasAttempts = false,
  className,
}: {
  paperId: string;
  hasAttempts?: boolean;
  className?: string;
}) {
  return (
    <Button asChild variant="outline" size="sm" className={className}>
      {/* A page can show many of these, so none is loaded in advance. */}
      <Link href={`/profile/attempts/${paperId}`} prefetch={false}>
        {hasAttempts ? <History /> : <NotebookPen />}
        {hasAttempts ? "History" : "Record attempt"}
      </Link>
    </Button>
  );
}
