import { Coquille } from "@/composants/Coquille";

export default function Application({ children }: { children: React.ReactNode }) {
  return <Coquille>{children}</Coquille>;
}
