import { Skeleton } from "@/components/ui/skeleton";

export default function AttemptsLoading() {
  return (
    <div
      role="status"
      className="container mx-auto max-w-3xl space-y-6 px-4 py-8"
    >
      <span className="sr-only">Loading your attempts</span>
      <Skeleton className="h-9 w-48" />
      <Skeleton className="h-56 w-full" />
      <Skeleton className="h-32 w-full" />
    </div>
  );
}
