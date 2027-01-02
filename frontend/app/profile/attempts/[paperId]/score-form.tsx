"use client";

import {
  useEffect,
  useId,
  useRef,
  useState,
  useSyncExternalStore,
  useTransition,
  type FormEvent,
  type ReactNode,
} from "react";
import { AlertCircle, Loader2 } from "lucide-react";
import { toast } from "sonner";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  localDate,
  readScore,
  type ChangeResult,
  type Score,
} from "@/lib/attempt-utils";
import { clearDraft, readDraft, saveDraft } from "./draft";

const never = () => () => {};

/** The student's own date. Empty on the server, which may be on another date. */
const useToday = () =>
  useSyncExternalStore(
    never,
    () => localDate(),
    () => ""
  );

/**
 * The marks and the date of an attempt. What the student typed stays until the
 * change is confirmed. Each submission has an ID, and trying it again uses the
 * same one, so the API cannot save an attempt twice.
 */
export default function ScoreForm({
  draftKey,
  maxMark,
  initial,
  submitLabel,
  onSubmit,
  onSaved,
  onCancel,
  messages,
}: {
  draftKey: string;
  maxMark: number;
  initial?: Score;
  submitLabel: string;
  onSubmit: (score: Score, requestId: string) => Promise<ChangeResult>;
  onSaved: () => void;
  onCancel?: () => void;
  messages: { unknown: ReactNode; conflict?: string; missing: string };
}) {
  const id = useId();
  const today = useToday();
  const [marks, setMarks] = useState(initial ? String(initial.marks) : "");
  const [date, setDate] = useState(initial?.attemptedOn ?? null);
  const [errors, setErrors] = useState<{
    marks?: string;
    attemptedOn?: string;
  }>({});
  const [failure, setFailure] = useState<string | null>(null);
  const [isUnconfirmed, setIsUnconfirmed] = useState(false);
  const [isPending, startTransition] = useTransition();
  const requestId = useRef<string | null>(null);
  const attemptedOn = date ?? today;

  // The server cannot read the draft, so this waits until after the first render.
  useEffect(() => {
    const draft = readDraft(draftKey);
    if (!draft) return;
    requestId.current = draft.requestId;
    setMarks(draft.marks);
    setDate(draft.attemptedOn);
    setIsUnconfirmed(true);
  }, [draftKey]);

  const forget = () => {
    requestId.current = null;
    clearDraft(draftKey);
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isPending) return;
    setFailure(null);
    setIsUnconfirmed(false);

    const result = readScore({ marks, attemptedOn }, maxMark, localDate());
    if ("errors" in result) {
      setErrors(result.errors);
      const field = result.errors.marks ? "marks" : "date";
      document.getElementById(`${id}-${field}`)?.focus();
      return;
    }
    setErrors({});
    requestId.current ??= crypto.randomUUID();
    const request = requestId.current;
    saveDraft(draftKey, { requestId: request, marks, attemptedOn });

    startTransition(async () => {
      const outcome = await onSubmit(result.score, request).catch(
        () => "unknown" as const // the request did not reach the site
      );
      // React ends the transition at an await, so this needs its own.
      startTransition(() => finish(outcome));
    });
  };

  const finish = (outcome: ChangeResult) => {
    switch (outcome) {
      case "saved":
        forget();
        setMarks("");
        setDate(null);
        onSaved();
        return;
      case "unknown":
        setIsUnconfirmed(true);
        return;
      case "signed-out":
        // The page opens the sign-in page. The draft fills in the form later.
        showSignedOut();
        return;
      case "invalid":
        setFailure(
          "These marks or this date were not accepted. Check them and try again."
        );
        return;
      case "missing":
        forget();
        toast.error(messages.missing); // the form may have disappeared
        return;
      case "conflict":
        // The ID is taken, so the next submission needs another one.
        forget();
        setFailure(messages.conflict ?? messages.missing);
    }
  };

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2">
        <div className="grid content-start gap-2">
          <Label htmlFor={`${id}-marks`}>Marks out of {maxMark}</Label>
          <Input
            id={`${id}-marks`}
            inputMode="numeric"
            autoComplete="off"
            autoFocus={Boolean(initial)}
            value={marks}
            onChange={(event) => setMarks(event.target.value)}
            readOnly={isPending}
            aria-invalid={Boolean(errors.marks)}
            aria-describedby={errors.marks && `${id}-marks-error`}
          />
          <FieldError id={`${id}-marks-error`} message={errors.marks} />
        </div>
        <div className="grid content-start gap-2">
          <Label htmlFor={`${id}-date`}>Date</Label>
          <Input
            id={`${id}-date`}
            type="date"
            max={today || undefined}
            value={attemptedOn}
            onChange={(event) => setDate(event.target.value)}
            readOnly={isPending}
            aria-invalid={Boolean(errors.attemptedOn)}
            aria-describedby={errors.attemptedOn && `${id}-date-error`}
          />
          <FieldError id={`${id}-date-error`} message={errors.attemptedOn} />
        </div>
      </div>

      {(failure || isUnconfirmed) && (
        <Alert variant="destructive">
          <AlertCircle />
          <AlertDescription className="block">
            {failure ?? messages.unknown}
          </AlertDescription>
        </Alert>
      )}

      <div className="flex gap-2">
        {/* Not "disabled", which would take away the keyboard focus. */}
        <Button
          type="submit"
          aria-disabled={isPending}
          className="aria-disabled:opacity-50"
        >
          {isPending && <Loader2 className="animate-spin" />}
          {isPending ? "Saving..." : submitLabel}
        </Button>
        {onCancel && (
          <Button
            type="button"
            variant="outline"
            disabled={isPending}
            onClick={() => {
              forget();
              onCancel();
            }}
          >
            Cancel
          </Button>
        )}
      </div>
    </form>
  );
}

function FieldError({ id, message }: { id: string; message?: string }) {
  return message ? (
    <p id={id} className="text-sm text-destructive">
      {message}
    </p>
  ) : null;
}

export const showSignedOut = () =>
  toast.error(
    "Your session has expired. Sign in, then open this page again. What you entered is kept in this tab.",
    { duration: 10_000 }
  );
