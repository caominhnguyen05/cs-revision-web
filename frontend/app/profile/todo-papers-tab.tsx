import { Button } from "@/components/ui/button";
import { Card, CardContent } from "@/components/ui/card";
import { completePaper } from "@/lib/actions/paper-actions";
import { getQuestionPaperUrl } from "@/lib/paper-utils";
import { CheckSquare, FileText, ListTodo, Plus } from "lucide-react";
import Link from "next/link";
import { useTransition } from "react";
import { toast } from "sonner";
import AttemptsLink from "@/components/attempts-link";

export default function TodoPastPapersTab({
  papers,
}: {
  papers: string[];
}) {
  const [isPending, startTransition] = useTransition();

  // The action revalidates this page, so the new list arrives as props.
  const handleCompletePaper = (paperId: string) =>
    startTransition(async () => {
      try {
        await completePaper(paperId);
        toast.success(`Completed paper: ${paperId}`);
      } catch {
        toast.error("Failed to mark paper as complete.");
      }
    });

  return (
    <div className="grid gap-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">
            Todo Past Papers
          </h1>
          <p className="text-muted-foreground">
            Past papers you&apos;ve scheduled to complete.
          </p>
        </div>

        <Button asChild>
          <Link href="/past-papers">
            <Plus className="mr-2 h-4 w-4" />
            Add To-do Paper
          </Link>
        </Button>
      </div>

      <div className="grid gap-4">
        {papers.length > 0 ? (
          papers.map((paperId) => (
            <Card key={paperId} className="py-0.2">
              <CardContent className="p-4 flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-2">
                  <ListTodo className="h-5 w-5 text-muted-foreground" />
                  <a
                    href={getQuestionPaperUrl(paperId) ?? undefined}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="font-mono font-medium hover:underline hover:text-primary transition-colors"
                  >
                    {paperId}
                  </a>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Button asChild variant="outline" size="sm">
                    <a
                      href={getQuestionPaperUrl(paperId) ?? undefined}
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      <FileText className="mr-2 h-4 w-4" />
                      View Paper
                    </a>
                  </Button>

                  <AttemptsLink paperId={paperId} />

                  <Button
                    size="sm"
                    className="cursor-pointer"
                    disabled={isPending}
                    onClick={() => handleCompletePaper(paperId)}
                  >
                    <CheckSquare className="mr-2 h-4 w-4" />
                    Mark as Complete
                  </Button>
                </div>
              </CardContent>
            </Card>
          ))
        ) : (
          <Card className="col-span-full">
            <CardContent className="flex items-center justify-center h-40">
              <div className="text-center">
                <ListTodo className="h-12 w-12 mx-auto text-muted-foreground mb-2" />
                <p className="text-muted-foreground">
                  Your to-do list is empty.
                </p>
                <p className="text-sm text-muted-foreground">
                  Go to the past papers section to add papers.
                </p>
              </div>
            </CardContent>
          </Card>
        )}
      </div>
    </div>
  );
}
