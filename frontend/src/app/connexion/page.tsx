import { Suspense } from "react";
import type { Metadata } from "next";
import { Connexion } from "./Connexion";

export const metadata: Metadata = { title: "Connexion" };

export default function Page() {
  return (
    <Suspense>
      <Connexion />
    </Suspense>
  );
}
