import type { Metadata } from "next";
import localFont from "next/font/local";
import { connection } from "next/server";
import "./globals.css";

// Polices servies par l'application elle-même : aucune requête vers un site extérieur (CSP stricte)
const geist = localFont({ src: "./polices/Geist.woff2", variable: "--police-sans", weight: "100 900" });
const geistMono = localFont({ src: "./polices/GeistMono.woff2", variable: "--police-mono", weight: "100 900" });

export const metadata: Metadata = {
  title: { default: "VigieSOC", template: "%s – VigieSOC" },
  description: "Gestion des incidents de cybersécurité",
};

export default async function Racine({ children }: { children: React.ReactNode }) {
  // La CSP porte un nonce différent à chaque requête : toutes les pages sont rendues à la demande
  await connection();
  return (
    <html lang="fr" className={`${geist.variable} ${geistMono.variable}`}>
      <body>{children}</body>
    </html>
  );
}
