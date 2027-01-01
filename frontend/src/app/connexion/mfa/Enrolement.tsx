"use client";

import { useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import QRCode from "qrcode";
import { appelerApi, ErreurApi } from "@/api/client";
import type { Enrolement as EnrolementDto } from "@/api/types";
import { Bandeau } from "@/composants/Bandeau";
import { Bouton } from "@/composants/Bouton";
import { CodeOtp } from "@/composants/CodeOtp";
import { PageCentree } from "@/composants/PageCentree";
import styles from "./Enrolement.module.css";

/** Clé en groupes de 4 caractères, plus facile à recopier. */
export function grouper(secret: string): string {
  return secret.replace(/(.{4})(?=.)/g, "$1 ");
}

/** E02 : le QR code est dessiné dans le navigateur (aucun service extérieur), avec la clé en texte en secours. */
export function Enrolement() {
  const routeur = useRouter();
  const canevas = useRef<HTMLCanvasElement>(null);
  const [enrolement, setEnrolement] = useState<EnrolementDto | null>(null);
  const [code, setCode] = useState("");
  const [erreur, setErreur] = useState("");
  const [enCours, setEnCours] = useState(false);

  useEffect(() => {
    appelerApi<EnrolementDto>("POST", "/api/auth/mfa/enrolement", undefined, { rediriger401: false })
      .then(setEnrolement)
      .catch((e: unknown) => {
        if (e instanceof ErreurApi && e.statut === 401) {
          routeur.replace("/connexion"); // pas de connexion en cours à cette étape
        } else {
          setErreur("Une erreur est survenue. Réessayez.");
        }
      });
  }, [routeur]);

  useEffect(() => {
    if (enrolement && canevas.current) {
      void QRCode.toCanvas(canevas.current, enrolement.uri, { width: 148, margin: 0 });
    }
  }, [enrolement]);

  async function activer(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setEnCours(true);
    setErreur("");
    try {
      await appelerApi("POST", "/api/auth/mfa/activation", { code }, { rediriger401: false });
      routeur.push("/");
    } catch (err) {
      setErreur(err instanceof ErreurApi ? err.detail : "Une erreur est survenue. Réessayez.");
      setCode("");
    } finally {
      setEnCours(false);
    }
  }

  return (
    <PageCentree large>
      <h1>Activer la double authentification</h1>
      <p className="sec">Elle est obligatoire pour tous les comptes.</p>
      {erreur && <Bandeau type="erreur"><b>{erreur}</b></Bandeau>}
      <ol className={styles.etapes}>
        <li>Scannez ce QR code avec votre application.</li>
      </ol>
      <div className={styles.qr}>
        <canvas ref={canevas} width={148} height={148} aria-label="QR code à scanner" role="img" />
      </div>
      <p className="sec">
        Ou saisissez cette clé : <code data-test="cle">{enrolement ? grouper(enrolement.secret) : "…"}</code>
      </p>
      <ol className={styles.etapes} start={2}>
        <li>Saisissez le code affiché.</li>
      </ol>
      <form onSubmit={activer}>
        <CodeOtp valeur={code} onChange={setCode} />
        <Bouton type="submit" variante="primaire" plein disabled={enCours || !enrolement || code.length !== 6}>
          Activer
        </Bouton>
      </form>
    </PageCentree>
  );
}
