const DATE_COMPLETE = new Intl.DateTimeFormat("fr-FR", {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
});

const DATE_SECONDES = new Intl.DateTimeFormat("fr-FR", {
  day: "2-digit",
  month: "2-digit",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  second: "2-digit",
});

const JOUR_MOIS = new Intl.DateTimeFormat("fr-FR", { day: "2-digit", month: "2-digit" });

/** `31/12/2026 14:32` (DESIGN.md § 7). */
export function dateComplete(iso: string): string {
  return DATE_COMPLETE.format(new Date(iso)).replace(",", "");
}

/** `31/12/2026 14:32:08` (journal d'audit). */
export function dateSecondes(iso: string): string {
  return DATE_SECONDES.format(new Date(iso)).replace(",", "");
}

/** `31/12`. */
export function jourMois(iso: string): string {
  return JOUR_MOIS.format(new Date(iso));
}

/** « il y a 25 min » sous 24 heures, la date complète au-delà. */
export function dateRelative(iso: string, maintenant = Date.now()): string {
  const minutes = Math.floor((maintenant - new Date(iso).getTime()) / 60_000);
  if (minutes < 1) return "à l’instant";
  if (minutes < 60) return `il y a ${minutes} min`;
  if (minutes < 24 * 60) return `il y a ${Math.floor(minutes / 60)} h`;
  return dateComplete(iso);
}

/** Une durée en minutes : « 45 min », « 5 h 40 », « 2 j 3 h ». */
export function duree(minutes: number): string {
  if (minutes < 60) return `${minutes} min`;
  const heures = Math.floor(minutes / 60);
  if (heures < 24) return `${heures} h ${String(minutes % 60).padStart(2, "0")}`;
  return `${Math.floor(heures / 24)} j ${heures % 24} h`;
}

export function initiales(nomComplet: string): string {
  const mots = nomComplet.trim().split(/\s+/);
  return ((mots[0]?.[0] ?? "") + (mots.length > 1 ? mots[mots.length - 1][0] : "")).toUpperCase();
}
