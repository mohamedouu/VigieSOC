"use client";

import { useState } from "react";
import {
  ArrowBendRightUp,
  ArrowsClockwise,
  Check,
  CheckCircle,
  Fingerprint,
  Info,
  LockSimple,
  PencilSimple,
  Play,
  PlusCircle,
  SealCheck,
  UserPlus,
  X,
  XCircle,
  type Icon,
} from "@phosphor-icons/react";
import { appelerApi, ErreurApi } from "@/api/client";
import type { CommentaireDto, EvenementDto, IncidentDto, TypeEvenement } from "@/api/types";
import { Bouton } from "@/composants/Bouton";
import { Erreur } from "@/composants/Etats";
import { Avatar } from "@/composants/Etiquettes";
import { dateComplete } from "@/composants/format";
import styles from "./Activite.module.css";

const ICONES: Record<TypeEvenement, Icon> = {
  DECLARATION: PlusCircle,
  DEMARRAGE: Play,
  RESOLUTION: CheckCircle,
  CLOTURE: CheckCircle,
  REJET: XCircle,
  DEMANDE: PencilSimple,
  DEMANDE_ACCEPTEE: Check,
  DEMANDE_REFUSEE: X,
  PROPOSITION_RECALCULEE: ArrowsClockwise,
  QUALIFICATION: SealCheck,
  A_REEVALUER: Info,
  AFFECTATION: UserPlus,
  REAFFECTATION: UserPlus,
  ESCALADE: ArrowBendRightUp,
  RECLASSEMENT: LockSimple,
  COMMENTAIRE: PencilSimple,
  INDICATEUR: Fingerprint,
};

type Element = { date: string } & ({ genre: "evenement"; e: EvenementDto } | { genre: "commentaire"; c: CommentaireDto });

interface Props {
  incident: IncidentDto;
  peutCommenter: boolean;
  onCommentaire: () => void;
}

/** Chronologie et commentaires mêlés par date, puis le formulaire de commentaire. */
export function Activite({ incident, peutCommenter, onCommentaire }: Props) {
  const [erreur, setErreur] = useState<unknown>(null);
  const [enCours, setEnCours] = useState(false);

  // Le commentaire lui-même est affiché avec son texte : l'événement « a ajouté un commentaire » ferait doublon
  const elements: Element[] = [
    ...incident.chronologie.filter((e) => e.type !== "COMMENTAIRE").map((e) => ({ genre: "evenement" as const, date: e.date, e })),
    ...incident.commentaires.map((c) => ({ genre: "commentaire" as const, date: c.date, c })),
  ].sort((a, b) => a.date.localeCompare(b.date));

  async function commenter(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const formulaire = e.currentTarget;
    const contenu = String(new FormData(formulaire).get("contenu") ?? "").trim();
    setEnCours(true);
    setErreur(null);
    try {
      await appelerApi("POST", `/api/incidents/${encodeURIComponent(incident.id)}/commentaires`, { contenu });
      formulaire.reset();
      onCommentaire();
    } catch (err) {
      setErreur(err instanceof ErreurApi && err.erreursParChamp.contenu ? new ErreurApi(400, "", err.erreursParChamp.contenu) : err);
    } finally {
      setEnCours(false);
    }
  }

  return (
    <>
      <ul className={styles.chronologie}>
        {elements.map((element, i) =>
          element.genre === "commentaire" ? (
            <li key={`c-${element.c.id}`} className={styles.commentaire}>
              <Avatar nom={element.c.auteur.nomComplet} />
              <div>
                <b>{element.c.auteur.nomComplet}</b>
                <time dateTime={element.c.date}>{dateComplete(element.c.date)}</time>
                <p>{element.c.contenu}</p>
              </div>
            </li>
          ) : (
            <Evenement key={`e-${i}`} e={element.e} />
          ),
        )}
      </ul>
      {peutCommenter && (
        <form className={styles.formulaire} onSubmit={commenter}>
          {erreur !== null && <Erreur erreur={erreur} />}
          <textarea name="contenu" rows={2} placeholder="Écrire un commentaire" aria-label="Commentaire" maxLength={2000} required />
          <Bouton type="submit" disabled={enCours}>
            Commenter
          </Bouton>
        </form>
      )}
    </>
  );
}

function Evenement({ e }: { e: EvenementDto }) {
  const Icone = ICONES[e.type];
  return (
    <li>
      <Icone size={16} color="var(--text-secondary)" aria-hidden="true" />
      <div>
        {e.auteur ? (
          <>
            <b>{e.auteur.nomComplet}</b> {e.description}
          </>
        ) : (
          e.description
        )}
        <time dateTime={e.date}>{dateComplete(e.date)}</time>
        {e.valeurAvant && (
          <p className={styles.ancienneValeur}>
            <span className="sec">Ancienne valeur :</span> {e.valeurAvant}
          </p>
        )}
      </div>
    </li>
  );
}
