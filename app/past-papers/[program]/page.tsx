import { notFound } from "next/navigation";
import { isProgram } from "@/lib/paper-utils";
import PastPapersLayoutPage from "./past-papers-layout";

export default async function Page({
  params,
}: {
  params: Promise<{ program: string }>;
}) {
  const { program } = await params;
  if (!isProgram(program)) notFound();

  return <PastPapersLayoutPage program={program} />;
}
