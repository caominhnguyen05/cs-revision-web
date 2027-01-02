"use client";

import { toast } from "sonner";
import { recordAttempt } from "@/lib/actions/attempt-actions";
import ScoreForm from "./score-form";

export default function RecordAttempt({
  paperId,
  maxMark,
}: {
  paperId: string;
  maxMark: number;
}) {
  return (
    <ScoreForm
      draftKey={paperId}
      maxMark={maxMark}
      submitLabel="Save attempt"
      onSubmit={(score, id) => recordAttempt(id, paperId, score)}
      onSaved={() => toast.success("Attempt saved.")}
      messages={{
        unknown: (
          <>
            We could not confirm that this attempt was saved. Try again: it will
            not be saved twice. Or{" "}
            {/* Another tab, so that this one keeps the form. */}
            <a
              href={`/profile/attempts/${paperId}`}
              target="_blank"
              className="font-medium underline"
            >
              check your history in a new tab
            </a>
            .
          </>
        ),
        conflict:
          "An earlier try was already saved with other values. Correct it in the list below. Saving again records another attempt.",
        missing: "This paper is no longer available, so nothing was saved.",
      }}
    />
  );
}
