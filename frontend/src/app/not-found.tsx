import type { Metadata } from "next";
import { Coquille } from "@/composants/Coquille";
import { PageIndisponible } from "@/composants/PageIndisponible";

export const metadata: Metadata = { title: "Page indisponible" };

export default function Introuvable() {
  return (
    <Coquille>
      <PageIndisponible />
    </Coquille>
  );
}
