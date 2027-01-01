import type { Metadata } from "next";
import { Enrolement } from "./Enrolement";

export const metadata: Metadata = { title: "Double authentification" };

export default function Page() {
  return <Enrolement />;
}
