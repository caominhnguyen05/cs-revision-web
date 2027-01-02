import { submittedPaperSearchHref } from "@/lib/paper-search-params";

export function GET(request: Request) {
  const query = new URL(request.url).searchParams;
  return new Response(null, {
    status: 303,
    headers: { Location: submittedPaperSearchHref(query), "Cache-Control": "no-store" },
  });
}
