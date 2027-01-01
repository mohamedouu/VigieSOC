import type { NextConfig } from "next";

/**
 * En développement seulement : si VIGIESOC_API_CIBLE est définie (ex. http://127.0.0.1:8080), le serveur Next.js
 * transmet /api au backend local pour que le navigateur reste sur une seule origine. En production, la variable est
 * absente : c'est Nginx qui route /api vers Spring Boot, et Next.js ne fait aucun appel serveur à serveur.
 */
const apiCible = process.env.VIGIESOC_API_CIBLE;

const nextConfig: NextConfig = {
  output: "standalone",
  reactStrictMode: true,
  poweredByHeader: false,
  // Aucune image distante : pas d'optimisation d'images (et pas de /_next/image)
  images: { unoptimized: true },
  async rewrites() {
    return apiCible ? [{ source: "/api/:chemin*", destination: `${apiCible}/api/:chemin*` }] : [];
  },
};

export default nextConfig;
