import { useTransition } from "react";
import {
  CheckCircle2,
  CheckSquare,
  FileText,
  ListPlus,
  ListX,
} from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardFooter,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import AttemptsLink from "@/components/attempts-link";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@/components/ui/tooltip";
import { addTodoPaper, removeTodoPaper } from "@/lib/actions/paper-actions";

export type PaperItem = {
  id: string;
  number: string; // "12" in "Paper 12"
  questionPaperUrl: string;
  markSchemeUrl: string;
  status: "todo" | "completed" | null;
  hasAttempts: boolean;
};

export function PaperCard({ paper }: { paper: PaperItem }) {
  return (
    <Card>
      <CardHeader className="flex flex-row items-center justify-between pb-2">
        <CardTitle className="text-base font-semibold">
          Paper {paper.number}
        </CardTitle>
        {paper.status === "completed" ? (
          <Tooltip>
            <TooltipTrigger aria-label="Completed">
              <CheckCircle2 className="h-6 w-6 text-green-500" />
            </TooltipTrigger>
            <TooltipContent>
              <p>Completed</p>
            </TooltipContent>
          </Tooltip>
        ) : (
          <TodoButton paperId={paper.id} isTodo={paper.status === "todo"} />
        )}
      </CardHeader>
      <CardContent className="flex justify-between items-center">
        <Button asChild variant="outline" size="sm">
          <a
            href={paper.questionPaperUrl}
            target="_blank"
            rel="noopener noreferrer"
          >
            <FileText className="mr-2 h-4 w-4" /> QP
          </a>
        </Button>
        <Button asChild size="sm">
          <a
            href={paper.markSchemeUrl}
            target="_blank"
            rel="noopener noreferrer"
          >
            <CheckSquare className="mr-2 h-4 w-4" /> MS
          </a>
        </Button>
      </CardContent>
      <CardFooter>
        <AttemptsLink
          paperId={paper.id}
          hasAttempts={paper.hasAttempts}
          className="w-full"
        />
      </CardFooter>
    </Card>
  );
}

function TodoButton({ paperId, isTodo }: { paperId: string; isTodo: boolean }) {
  const [isPending, startTransition] = useTransition();
  const label = isTodo ? "Remove from To-do" : "Add to To-do";

  // The actions revalidate this page, so the new status arrives as props.
  const handleClick = () =>
    startTransition(async () => {
      try {
        if (isTodo) {
          await removeTodoPaper(paperId);
          toast.info("Removed from your To-do list.");
        } else {
          await addTodoPaper(paperId);
          toast.success("Added to your To-do list!");
        }
      } catch {
        toast.error(
          `Failed to ${isTodo ? "remove" : "add"} paper. Please try again.`
        );
      }
    });

  return (
    <Tooltip>
      <TooltipTrigger asChild>
        <Button
          variant="ghost"
          size="icon"
          aria-label={label}
          disabled={isPending}
          onClick={handleClick}
          className="h-8 w-8"
        >
          {isTodo ? (
            <ListX className="h-5 w-5 text-destructive" />
          ) : (
            <ListPlus className="h-5 w-5 text-primary" />
          )}
        </Button>
      </TooltipTrigger>
      <TooltipContent>
        <p>{label}</p>
      </TooltipContent>
    </Tooltip>
  );
}
