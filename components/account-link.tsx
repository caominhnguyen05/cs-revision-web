import Link from "next/link";
import { User } from "lucide-react";
import { Button } from "@/components/ui/button";
import { authClient } from "@/lib/auth-client";
import { cn } from "@/lib/utils";

/**
 * Reads the session in the browser. Reading it on the server would make every
 * page that shows the navigation bar render on each request.
 */
export function AccountLink({
  className,
  onClick,
}: {
  className?: string;
  onClick?: () => void;
}) {
  const { data: session, isPending } = authClient.useSession();

  // Keep the space so that nothing moves when the answer arrives.
  if (isPending) return <div className={cn("h-9", className)} />;

  return (
    <Button
      asChild
      variant="outline"
      className={cn("bg-white", className)}
      onClick={onClick}
    >
      <Link href={session ? "/profile" : "/auth"}>
        <User className="h-4 w-4 mr-1.5" />
        {session ? "My Profile" : "Sign In"}
      </Link>
    </Button>
  );
}
