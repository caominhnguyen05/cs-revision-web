import { getSession } from "@/lib/session";
import AuthenticationForm from "./auth-form";
import { redirect } from "next/navigation";

export default async function AuthenticationPage() {
  const session = await getSession();

  if (session) {
    redirect("/profile");
  }

  return (
    <div className="flex items-center justify-center bg-background py-8 px-4">
      <div className="w-full max-w-md">
        <AuthenticationForm />
      </div>
    </div>
  );
}
