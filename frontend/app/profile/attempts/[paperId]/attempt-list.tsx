"use client";

import { useRef, useState, useTransition } from "react";
import { Loader2, Pencil, Trash2 } from "lucide-react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import { correctAttempt, deleteAttempt } from "@/lib/actions/attempt-actions";
import {
  formatDate,
  formatPercentage,
  type Attempt,
} from "@/lib/attempt-utils";
import ScoreForm, { showSignedOut } from "./score-form";

export default function AttemptList({ attempts }: { attempts: Attempt[] }) {
  const heading = useRef<HTMLHeadingElement>(null);

  return (
    <section className="space-y-4">
      <h2
        ref={heading}
        tabIndex={-1}
        className="text-xl font-semibold outline-none"
      >
        History
      </h2>
      {attempts.length === 0 ? (
        <p className="text-muted-foreground">
          You have not recorded an attempt at this paper yet.
        </p>
      ) : (
        <ol aria-label="Attempts, newest first" className="divide-y rounded-xl border">
          {attempts.map((attempt) => (
            <AttemptItem
              key={attempt.id}
              attempt={attempt}
              isOnly={attempts.length === 1}
              // The button that had the focus is gone.
              onDeleted={() => heading.current?.focus()}
            />
          ))}
        </ol>
      )}
    </section>
  );
}

function AttemptItem({
  attempt,
  isOnly,
  onDeleted,
}: {
  attempt: Attempt;
  isOnly: boolean;
  onDeleted: () => void;
}) {
  const [open, setOpen] = useState<"edit" | "delete" | null>(null);
  // The button that gets the focus back when its form closes.
  const [closed, setClosed] = useState<"edit" | "delete" | null>(null);
  const close = () => {
    setClosed(open);
    setOpen(null);
  };
  const date = formatDate(attempt.attemptedOn);

  return (
    <li className="space-y-4 p-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <p className="font-medium">{date}</p>
          <p className="text-sm text-muted-foreground">
            {attempt.marks} out of {attempt.maxMark} (
            {formatPercentage(attempt.percentage)})
          </p>
        </div>
        {!open && (
          <div className="flex gap-2">
            <Button
              variant="outline"
              size="sm"
              autoFocus={closed === "edit"}
              aria-label={`Edit attempt of ${date}`}
              onClick={() => setOpen("edit")}
            >
              <Pencil /> Edit
            </Button>
            <Button
              variant="outline"
              size="sm"
              autoFocus={closed === "delete"}
              aria-label={`Delete attempt of ${date}`}
              onClick={() => setOpen("delete")}
            >
              <Trash2 /> Delete
            </Button>
          </div>
        )}
      </div>

      {open === "edit" && (
        <ScoreForm
          maxMark={attempt.maxMark}
          initial={attempt}
          submitLabel="Save changes"
          draftKey={attempt.id}
          onSubmit={(score) => correctAttempt(attempt.id, score)}
          onSaved={() => {
            toast.success("Attempt updated.");
            close();
          }}
          onCancel={close}
          messages={{
            unknown:
              "We could not confirm that your change was saved. You can safely try again.",
            missing: "This attempt was deleted, perhaps in another tab.",
          }}
        />
      )}
      {open === "delete" && (
        <ConfirmDelete
          attemptId={attempt.id}
          isOnly={isOnly}
          onDeleted={onDeleted}
          onCancel={close}
        />
      )}
    </li>
  );
}

function ConfirmDelete({
  attemptId,
  isOnly,
  onDeleted,
  onCancel,
}: {
  attemptId: string;
  isOnly: boolean;
  onDeleted: () => void;
  onCancel: () => void;
}) {
  const [isPending, startTransition] = useTransition();
  const [hasFailed, setHasFailed] = useState(false);

  const handleDelete = () =>
    startTransition(async () => {
      const result = await deleteAttempt(attemptId).catch(
        () => "unknown" as const
      );
      // "missing": an earlier request or another tab has deleted it.
      if (result === "saved" || result === "missing") {
        toast.success("Attempt deleted.");
        onDeleted();
      } else if (result === "signed-out") {
        showSignedOut();
      } else {
        startTransition(() => setHasFailed(true));
      }
    });

  return (
    <div role="group" aria-label="Delete this attempt?" className="space-y-3">
      <p className="text-sm">
        Delete this attempt? This cannot be undone.{" "}
        {isOnly
          ? "It is the only one, so the paper stays completed only if you also marked it as complete."
          : "The paper stays completed, because you have other attempts."}
      </p>
      {hasFailed && (
        <p role="alert" className="text-sm text-destructive">
          We could not confirm that the attempt was deleted. You can safely try
          again.
        </p>
      )}
      <div className="flex gap-2">
        <Button
          variant="destructive"
          size="sm"
          disabled={isPending}
          onClick={handleDelete}
        >
          {isPending && <Loader2 className="animate-spin" />}
          Delete attempt
        </Button>
        <Button
          variant="outline"
          size="sm"
          autoFocus
          disabled={isPending}
          onClick={onCancel}
        >
          Cancel
        </Button>
      </div>
    </div>
  );
}
