import type { Metadata } from "next";
import { Declaration } from "./Declaration";

export const metadata: Metadata = { title: "Déclarer un incident" };

export default function Page() {
  return <Declaration />;
}
