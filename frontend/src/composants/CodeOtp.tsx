"use client";

import { useRef } from "react";
import styles from "./CodeOtp.module.css";

const LONGUEUR = 6;

interface Props {
  valeur: string;
  onChange: (code: string) => void;
  autoFocus?: boolean;
}

/** Les six cases du code à usage unique : chaque chiffre saisi passe à la case suivante ; un code collé remplit tout. */
export function CodeOtp({ valeur, onChange, autoFocus }: Props) {
  const cases = useRef<(HTMLInputElement | null)[]>([]);

  function remplacer(position: number, chiffres: string) {
    const tableau = Array.from({ length: LONGUEUR }, (_, i) => valeur[i] ?? "");
    let i = position;
    for (const c of chiffres) {
      if (i >= LONGUEUR) break;
      tableau[i++] = c;
    }
    onChange(tableau.join(""));
    cases.current[Math.min(i, LONGUEUR - 1)]?.focus();
  }

  function saisie(position: number, e: React.ChangeEvent<HTMLInputElement>) {
    const chiffres = e.target.value.replace(/\D/g, "");
    if (chiffres === "") {
      const tableau = Array.from({ length: LONGUEUR }, (_, i) => valeur[i] ?? "");
      tableau[position] = "";
      onChange(tableau.join(""));
      return;
    }
    remplacer(position, chiffres);
  }

  function touche(position: number, e: React.KeyboardEvent<HTMLInputElement>) {
    if (e.key === "Backspace" && !valeur[position] && position > 0) {
      cases.current[position - 1]?.focus();
    } else if (e.key === "ArrowLeft" && position > 0) {
      cases.current[position - 1]?.focus();
    } else if (e.key === "ArrowRight" && position < LONGUEUR - 1) {
      cases.current[position + 1]?.focus();
    }
  }

  return (
    <div className={styles.otp} role="group" aria-label="Code à 6 chiffres">
      {Array.from({ length: LONGUEUR }, (_, i) => (
        <input
          key={i}
          ref={(el) => {
            cases.current[i] = el;
          }}
          inputMode="numeric"
          autoComplete={i === 0 ? "one-time-code" : "off"}
          aria-label={`Chiffre ${i + 1}`}
          value={valeur[i] ?? ""}
          onChange={(e) => saisie(i, e)}
          onKeyDown={(e) => touche(i, e)}
          onFocus={(e) => e.target.select()}
          autoFocus={autoFocus && i === 0}
        />
      ))}
    </div>
  );
}
