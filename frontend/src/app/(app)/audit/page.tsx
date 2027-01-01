import { Suspense } from "react";
import type { Metadata } from "next";
import { JournalAudit } from "./JournalAudit";

export const metadata: Metadata = { title: "Journal d’audit" };

export default function Page() {
  return (
    <Suspense>
      <JournalAudit />
    </Suspense>
  );
}
