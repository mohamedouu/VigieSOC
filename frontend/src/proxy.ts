import { NextResponse, type NextRequest } from "next/server";

const enDeveloppement = process.env.NODE_ENV !== "production";

/**
 * Content Security Policy stricte avec un nonce par requête (ES-07) et en-têtes de sécurité des pages (ES-14).
 * Next.js lit le nonce dans l'en-tête Content-Security-Policy de la requête et l'applique à ses propres scripts.
 * HSTS est posé par Nginx, qui termine la connexion TLS.
 */
export function proxy(requete: NextRequest) {
  const nonce = Buffer.from(crypto.randomUUID()).toString("base64");
  const csp = [
    "default-src 'self'",
    // 'unsafe-eval' seulement en développement : React s'en sert pour reconstruire les piles d'erreurs
    `script-src 'nonce-${nonce}' 'strict-dynamic'${enDeveloppement ? " 'unsafe-eval'" : ""}`,
    `style-src 'self' 'nonce-${nonce}'`,
    "img-src 'self'",
    "font-src 'self'",
    "connect-src 'self'",
    "frame-ancestors 'none'",
    "base-uri 'none'",
    "form-action 'self'",
    "object-src 'none'",
  ].join("; ");

  const entetesRequete = new Headers(requete.headers);
  entetesRequete.set("Content-Security-Policy", csp);
  const reponse = NextResponse.next({ request: { headers: entetesRequete } });
  reponse.headers.set("Content-Security-Policy", csp);
  reponse.headers.set("X-Content-Type-Options", "nosniff");
  reponse.headers.set("Referrer-Policy", "no-referrer");
  reponse.headers.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
  return reponse;
}

export const config = {
  // Toutes les pages ; pas les fichiers statiques ni /api (servi par le backend derrière Nginx)
  matcher: [
    {
      source: "/((?!api/|_next/static|_next/image|favicon.ico).*)",
      missing: [
        { type: "header", key: "next-router-prefetch" },
        { type: "header", key: "purpose", value: "prefetch" },
      ],
    },
  ],
};
