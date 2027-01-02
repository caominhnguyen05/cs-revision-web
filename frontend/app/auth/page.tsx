import { isPaperId } from "@/lib/paper-utils";
import { getSession } from "@/lib/session";
import AuthenticationForm from "./auth-form";
import { redirect } from "next/navigation";

export default async function AuthenticationPage({
  searchParams,
}: {
  searchParams: Promise<{ paper?: string | string[] }>;
}) {
  // The paper whose attempts page asked for the sign-in. The address holds only
  // its ID, so a link to this page cannot send a student to another site.
  const { paper } = await searchParams;
  const attemptsPath = isPaperId(paper) ? `/profile/attempts/${paper}` : null;
  const session = await getSession();

  if (session) {
    redirect(attemptsPath ?? "/profile");
  }

  return (
    <div className="flex items-center justify-center bg-background py-8 px-4">
      <div className="w-full max-w-md">
        <AuthenticationForm returnTo={attemptsPath ?? "/"} />
      </div>
    </div>
  );
}
