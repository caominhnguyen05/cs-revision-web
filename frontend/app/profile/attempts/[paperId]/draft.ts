import { isAttemptId } from "@/lib/attempt-utils";

// What a student submitted, kept in this tab until the API has answered. The
// form disappears if the session has expired (the page then opens the sign-in
// page) or if the page is reloaded after a request without an answer.

export type Draft = { requestId: string; marks: string; attemptedOn: string };

const storageKey = (key: string) => `attempt-draft:${key}`;

// Storage can be switched off. Then a draft lasts as long as the form.
export const saveDraft = (key: string, draft: Draft) => {
  try {
    sessionStorage.setItem(storageKey(key), JSON.stringify(draft));
  } catch {}
};

export const clearDraft = (key: string) => {
  try {
    sessionStorage.removeItem(storageKey(key));
  } catch {}
};

export const readDraft = (key: string): Draft | null => {
  try {
    const draft = JSON.parse(sessionStorage.getItem(storageKey(key)) ?? "null");
    return isAttemptId(draft?.requestId) &&
      typeof draft.marks === "string" &&
      typeof draft.attemptedOn === "string"
      ? draft
      : null;
  } catch {
    return null;
  }
};
