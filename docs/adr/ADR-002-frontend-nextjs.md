# ADR-002 — Next.js pour le frontend

- **Date** : 28 décembre 2026
- **Statut** : Accepté

## Contexte
L'interface compte 12 écrans, en français, pour des utilisateurs connectés. Elle affiche des données sensibles : elle doit donc recevoir le minimum d'informations et ne prendre **aucune** décision de sécurité.

## Options envisagées
| Critère (poids) | Next.js | React + Vite | Angular |
|---|:-:|:-:|:-:|
| Sécurité (30 %) | 3 | 4 | 5 |
| Maturité et écosystème (20 %) | 5 | 5 | 5 |
| Facilité de test (20 %) | 4 | 5 | 5 |
| Adéquation au projet (20 %) | 5 | 4 | 4 |
| Coût et effort (10 %) | 4 | 4 | 3 |
| **Score pondéré** | **4,1** | **4,4** | **4,6** |

Notes de 1 à 5, estimées par l'équipe. Les scores sont proches. Next.js perd des points en sécurité, car il ajoute un serveur à protéger.

## Décision
Nous choisissons **Next.js 16 (App Router, TypeScript)** (16.5.3 au 28 décembre 2026) avec **Node.js 26 LTS**, malgré un score un peu plus bas : sa faiblesse est connue et compensée par les quatre mesures ci-dessous.

## Justification (pourquoi celle-ci et pas les autres)
- **Pourquoi Next.js :** les pages sont préparées côté serveur. Le serveur Next.js interroge l'API sur le réseau Docker interne `back`, et le navigateur ne reçoit que les données affichées. Les routes, les mises en page et les pages d'erreur (403, 404) sont fournies, sans bibliothèque supplémentaire.
- **Pourquoi pas React + Vite :** plus léger, mais tout s'exécute dans le navigateur, et il faut ajouter soi-même le routage et le chargement des données.
- **Pourquoi pas Angular :** très bonnes protections intégrées, mais une structure plus lourde que nécessaire pour 12 écrans.

## Conséquences
**Mesures qui compensent la faiblesse :**
1. **Aucune règle de sécurité dans Next.js** : tout est vérifié par Spring Security. Même si Next.js est contourné, l'API refuse.
2. Version corrigée obligatoire. En décembre 2025, la faille CVE-2025-55182 permettait l'exécution de code à distance sur les versions non corrigées.
3. Conteneur non-root, sans accès au réseau `data` : le frontend ne peut pas joindre la base.
4. Utilisation simple : pas de *Server Actions*, pas d'accès à la base depuis Next.js.

**Ce qu'il faudra surveiller :** Next.js utilise des scripts intégrés à la page ; une Content Security Policy stricte (ES-07) demande donc un **nonce** (valeur unique à chaque réponse).

## Sources
- Next.js, avis de sécurité : https://nextjs.org/blog/CVE-2025-66478
