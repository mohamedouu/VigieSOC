# VISION — VigieSOC

> Version 2.1 — 30 décembre 2026 (alignée sur le cahier des charges v1.4). Version 2 — 12 décembre 2026. Version 1 — 10 novembre 2026.

## 1. Le besoin
Dans beaucoup d'organisations, les incidents de cybersécurité (compte compromis, poste infecté, fuite de données) sont suivis par e-mail ou dans des tableurs : pas de traçabilité, pas de contrôle d'accès fin, et des informations très sensibles exposées.

**VigieSOC** est une plateforme web sécurisée pour **déclarer, qualifier, affecter, traiter et clôturer** les incidents de cybersécurité, en garantissant :
- la **confidentialité** des incidents (niveaux d'habilitation) ;
- la **traçabilité** de chaque action (journal d'audit infalsifiable) ;
- un **cycle de vie conforme**, spécifié et prouvé en **Event-B** (Rodin) ;
- une **aide à la qualification** fondée sur des normes internationales, toujours validée par un humain.

## 2. Contexte académique
- Projet du module **M18 — Projet de Développement de Systèmes Sécurisés** (Master 2I2S, UM5 Rabat), en binôme.
- Soutenance : **fin janvier 2027**. Évaluation : 50 % rapport, 50 % présentation et démonstration.
- Exigences obligatoires de l'encadrante :
  1. **Avant** : montrer une vulnérabilité ou une menace dans un environnement de test ;
  2. **Après** : mettre en place une contre-mesure ;
  3. **Validation** : prouver par des tests l'efficacité de la contre-mesure.
- Attentes du jury : comprendre le sujet, soigner la conception (UML) et justifier chaque choix technologique.

## 3. Critères de réussite
- Les 3 scénarios prioritaires (S1, S2, S3) sont démontrés sur **v0-vulnerable**, corrigés sur **v1-secure**, et validés par des tests chiffrés ; S4 et S5 ensuite.
- Le modèle Event-B (M0 → M1 → M2) est entièrement prouvé sous Rodin et relié au code et aux tests.
- Chaque règle de gestion (RG-01 à RG-19) et chaque règle de pré-qualification (G1–G7, C1–C4) est couverte par des tests.
- L'application se lance en local en suivant le README.
- Phase finale, si le temps le permet : le pipeline CI/CD bloque une vulnérabilité critique (S6), puis Wazuh crée des incidents automatiquement.

## 4. Les utilisateurs (5 rôles)
| Rôle | Ce qu'il peut faire |
|---|---|
| **Déclarant** (employé) | Déclarer un incident, suivre et commenter **ses propres** incidents, demander leur modification |
| **Analyste SOC (N1)** | Trier les nouveaux incidents (valider ou corriger la qualification proposée) ; traiter, escalader et résoudre les incidents **qui lui sont assignés** ; décider des demandes de modification de ces incidents ; toujours dans la limite de son habilitation |
| **Responsable SOC** | Assigner (à un analyste habilité), rejeter, clôturer ; valider ou corriger une qualification ; seul à classer un incident « Secret » ; décider des demandes des incidents non assignés ; ne traite pas lui-même les incidents |
| **Administrateur** | Gérer les comptes, les rôles et les habilitations ; **n'accède pas au contenu des incidents** (séparation des tâches) |
| **Auditeur** | Lire le journal d'audit et vérifier son intégrité ; **aucune modification possible** |

**Niveaux de confidentialité** : Public < Interne < Confidentiel < Secret.
Règle : un utilisateur lit un incident seulement si **son habilitation ≥ la classification de l'incident** (principe « No Read Up »). Un incident n'est assigné qu'à un analyste assez habilité.

**Modèle de contrôle d'accès : hybride RBAC + ABAC.** Le RBAC donne les permissions par rôle ; l'ABAC décide objet par objet (habilitation, propriété, affectation, statut, séparation des tâches, MFA). Détail : `securite/CONTROLE-ACCES.md`.

## 5. Le cycle de vie d'un incident
```
Nouveau ──► Qualifié ──► Assigné ──► En cours ──► Résolu ──► Clôturé
               │
               └──► Rejeté (faux positif)
```
Règles principales (invariants Event-B) :
- un incident « Assigné » ou « En cours » a **toujours** un analyste responsable, assez habilité ;
- seul le Responsable SOC clôture ou rejette, et jamais tant qu'une demande de modification est en attente ;
- un incident clôturé ou rejeté n'est plus modifiable.

## 6. Parcours principaux
| # | Acteur | Parcours |
|---|---|---|
| P1 | Déclarant | Se connecte → déclare un incident (questions simples) → suit son statut → commente → demande une modification si besoin |
| P2 | Analyste | Trie les nouveaux incidents (valide ou corrige la proposition) → traite ses incidents assignés → escalade si besoin → résout |
| P3 | Responsable | Voit les incidents qualifiés → assigne à un analyste habilité ou rejette → suit les délais → vérifie le compte rendu → clôture |
| P4 | Auditeur | Consulte le journal d'audit → lance la vérification d'intégrité → voit le résultat |
| P5 | Administrateur | Crée un compte → attribue rôle et habilitation → impose la MFA |

## 7. Liste des écrans (MVP)
| ID | Écran | Rôles |
|---|---|---|
| E01 | Connexion (identifiant + mot de passe, puis code MFA) | Tous |
| E02 | Enrôlement MFA (QR code TOTP) | Tous, au premier accès |
| E03 | Tableau de bord (contenu adapté au rôle) | Tous |
| E04 | Liste des incidents (filtres : statut, gravité, classification, catégorie) | Déclarant (les siens), Analyste, Responsable |
| E05 | Déclaration d'un incident (questions Q1 à Q3) | Déclarant, Analyste, Responsable |
| E06 | Détail d'un incident : informations, chronologie, commentaires, demandes de modification, actions selon le statut | Selon rôle et habilitation |
| E07 | Qualification : proposition, règle appliquée, récupérabilité (Q4), valider ou corriger avec justification | Analyste, Responsable |
| E08 | Demande de modification (saisie) et décision (accepter ou refuser avec motif) | Déclarant ; Analyste assigné ou Responsable |
| E09 | Affectation et escalade (fenêtre dans E06) | Responsable ; Analyste pour l'escalade |
| E10 | Journal d'audit + vérification d'intégrité | Auditeur |
| E11 | Administration : utilisateurs, rôles, habilitations | Administrateur |
| E12 | Pages système : accès refusé (403), introuvable (404), session expirée | Tous |

## 8. Périmètre
**MVP** : cycle de vie complet, 5 rôles, habilitations, pré-qualification normée, demandes de modification, chronologie et commentaires, tableau de bord, journal d'audit chaîné, MFA.

**Lot 2 (seulement si le MVP est validé)** : pièces jointes, export PDF du rapport d'incident ; scénarios S4 et S5 complets.

**Phase finale (seulement si tout le reste est terminé)** : pipeline DevSecOps (scénario S6), puis Wazuh : une attaque détectée sur la plateforme crée automatiquement un incident.

**Hors périmètre** : application mobile, interface multilingue, intelligence artificielle, haute disponibilité, automatisation de type SOAR.

## 9. Scénarios de sécurité (Avant / Après / Validation)
| # | Menace (v0) | Contre-mesure (v1) | Validation |
|---|---|---|---|
| S1 ★ | IDOR : lecture d'un incident non autorisé en changeant l'identifiant | Contrôle d'accès par objet RBAC + ABAC, dérivé des invariants Event-B | Tests d'autorisation, ZAP |
| S2 ★ | XSS stockée dans la description d'un incident | Validation des entrées, encodage des sorties, CSP, WAF | Charges XSS rejouées sur v0 et v1 |
| S3 ★ | Force brute sur la connexion | Argon2id, MFA TOTP, limitation des tentatives, verrouillage | Hydra en laboratoire, taux de réussite mesuré |
| S4 | Altération du journal d'audit | Journal en ajout seul, chaîné par hachage SHA-256 | Altération détectée par la vérification d'intégrité |
| S5 | Vol de la base de données | Chiffrement AES-256-GCM des champs sensibles | Données volées illisibles |
| S6 | Dépendance vulnérable ou secret commité — phase finale | Barrières du pipeline CI/CD | Pipeline bloqué |

★ = prioritaire. Les attaques ne sont exécutées que sur notre propre environnement de test.

## 10. Contraintes
- **Délai** : soutenance fin janvier 2027 ; développement **en local** d'abord.
- **Équipe** : binôme ; Mohamedou réalise le développement, Yassine relit et contrôle sur GitHub.
- **Matériel** : PC Windows 10, 16 Go de RAM, Docker Desktop.
- **Plateforme** : web, écran d'ordinateur d'abord, interface en français.
- **Budget** : 0 € (outils gratuits et open source).
