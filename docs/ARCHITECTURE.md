# ARCHITECTURE — VigieSOC

> Version 0.3 — 30 décembre 2026 (versions des composants fixées).
> Version 0.2 — 12 décembre 2026 (réseaux Docker précisés, journal d'audit dans un schéma PostgreSQL protégé, diagramme de déploiement UML).
> Version 0.1 — 12 décembre 2026. Synthèse de l'architecture présentée dans le rapport d'avancement (section 7).
> Les justifications détaillées des choix sont dans les fiches `docs/adr/`.

## 1. Vue d'ensemble
Architecture en trois niveaux (présentation, application, données), conteneurisée avec Docker Compose. Chaque niveau est placé dans un réseau Docker séparé : un attaquant qui compromet un composant ne peut pas atteindre directement les autres.

Schéma : `docs/architecture/architecture.png` (source `architecture.svg`).
Diagramme de déploiement UML : `docs/conception/diagrammes/08-deploiement.png` (source `sources/08-deploiement.dot`).

## 2. Les cinq zones
| Zone | Contenu | Réseau | Phase |
|---|---|---|---|
| ① Frontale (DMZ) | Nginx + ModSecurity (OWASP CRS) : TLS, WAF, limitation de débit, en-têtes HTTP | `front` | Développement |
| ② Applicative | Frontend Next.js (réseau `front` seulement) ; Backend Spring Boot (Spring Security, MFA TOTP, RBAC + ABAC, validation, journalisation ; réseaux `front` + `back` + `data`) | `front`, `back` | Développement |
| ③ Données (isolée) | PostgreSQL : schéma `app` (incidents, comptes) et schéma `audit` (journal chaîné) | `data` (réseau interne Docker, sans accès extérieur ; seul le backend y est relié) | Développement |
| ④ Chaîne DevSecOps | GitHub Actions : Gitleaks → Semgrep → Dependency-Check → Trivy → ZAP, barrière bloquante | — | **Phase finale** |
| ⑤ Supervision | Wazuh (SIEM), webhook signé HMAC vers le backend | `supervision` (Wazuh + backend) | **Phase finale** |

## 3. Composants et rôle dans la sécurité
| Composant | Rôle | Apport de sécurité |
|---|---|---|
| Nginx + ModSecurity | Point d'entrée unique, reverse proxy | Terminaison TLS, filtrage des attaques web, en-têtes de sécurité, limitation de débit |
| Frontend Next.js | Interface utilisateur | Encodage des sorties, Content Security Policy ; aucune règle de sécurité seulement côté navigateur |
| Backend Spring Boot | API REST en couches (contrôleur, service, accès aux données) | Authentification MFA, RBAC + ABAC, validation des entrées, CSRF, journalisation |
| PostgreSQL | Stockage des incidents et des comptes | Réseau isolé, compte à moindre privilège, champs sensibles chiffrés (AES-256-GCM) |
| Journal d'audit | Trace de chaque action et de chaque refus | Schéma `audit` : le rôle applicatif n'a que les droits INSERT et SELECT (ajout seul) ; chaînage SHA-256 : toute altération est détectée |

## 4. Flux principaux
1. Navigateur → Nginx (HTTPS, seul port publié : 443) → Next.js (pages) ou Spring Boot (`/api`), sur le réseau `front`.
1b. Aucun appel serveur à serveur : Next.js ne parle jamais à Spring Boot. Le navigateur appelle `/api` (même origine, à travers Nginx) ; le frontend n'est donc relié qu'au réseau `front`.
2. Spring Boot → PostgreSQL (JDBC, réseau `data`, compte applicatif sans droits d'administration).
3. Spring Boot → journal d'audit (ajout seul).
4. Phase finale : Wazuh → Spring Boot (webhook signé HMAC, horodatage anti-rejeu).

## 5. Modules du backend (proposition, à confirmer lors de l'initialisation)
| Module | Contenu | Exigences |
|---|---|---|
| `auth` | comptes, Argon2id, verrouillage, MFA TOTP, sessions | BF-01 à BF-05, ES-01 à ES-04, ES-19 |
| `incident` | modèle, cycle de vie, commentaires, chronologie | BF-06 à BF-16, RG-01 à RG-03 |
| `access` | `IncidentAccessPolicy` (ABAC, règles A1 à A8), permissions (RBAC) | ES-05, ES-18, RG-04 à RG-08, RG-17, RG-19 |
| `qualification` | règles G1–G7 et C1–C4, propositions | BF-26, BF-27, RG-15, RG-16 |
| `modification` | demandes de modification | BF-23 à BF-25, RG-10 à RG-14, RG-18 |
| `audit` | journal chaîné, vérification d'intégrité | BF-20, BF-21, ES-12, ES-20 |

## 6. Versions (fixées le 30 décembre 2026)
| Composant | Version | Justification |
|---|---|---|
| Java / Spring Boot | 25 LTS (Temurin) / 4.2.1 | version à support long ; branche 4.2 maintenue jusqu'à fin 2027 |
| Node.js / Next.js / React | 26 LTS / 16.5.3 / 19.3.1 | version à support long ; dernière version stable |
| Playwright | 1.66 | tests de bout en bout (interface et frontal) |
| PostgreSQL | 18.7 | version majeure déjà corrigée plusieurs fois (voir ADR-003) |
| Nginx / ModSecurity / OWASP CRS | image `owasp/modsecurity-crs:4.25.2-nginx-alpine-lts` | image officielle, branche à support long |
