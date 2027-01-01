import { Suspense } from "react";
import type { Metadata } from "next";
import { ListeIncidents } from "./ListeIncidents";

export const metadata: Metadata = { title: "Incidents" };

export default function Page() {
  return (
    <Suspense>
      <ListeIncidents />
    </Suspense>
  );
}
