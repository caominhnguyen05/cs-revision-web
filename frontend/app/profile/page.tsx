import { getSession } from "@/lib/session";
import DashboardClientPage from "./profile-dashboard";
import { redirect } from "next/navigation";
import { getPastPaperLists } from "@/lib/actions/paper-actions";

export default async function DashboardPage() {
  const session = await getSession();

  if (!session) {
    redirect("/auth");
  }

  const paperLists = await getPastPaperLists();

  // Pass only what the page shows: the full session includes the session token.
  const { name, email, image } = session.user;

  return (
    <DashboardClientPage
      user={{ name, email, image }}
      initialPaperLists={paperLists}
    />
  );
}
