import { Suspense } from "react";
import type { Metadata } from "next";
import { Utilisateurs } from "./Utilisateurs";

export const metadata: Metadata = { title: "Utilisateurs" };

export default function Page() {
  return (
    <Suspense>
      <Utilisateurs />
    </Suspense>
  );
}
