# VISION — VigieSOC

> Version 1 — 10 novembre 2026 — à valider par Mohamedou

## 1. Le besoin
Dans beaucoup d'organisations, les incidents de cybersécurité (compte compromis, poste infecté, fuite de données) sont suivis par e-mail ou dans des tableurs : pas de traçabilité, pas de contrôle d'accès fin, et des informations très sensibles exposées.

**VigieSOC** est une plateforme web sécurisée pour **déclarer, qualifier, affecter, traiter et clôturer** les incidents de cybersécurité, en garantissant :
- la **confidentialité** des incidents (niveaux d'habilitation) ;
- la **traçabilité** de chaque action (journal d'audit infalsifiable) ;
- un **cycle de vie conforme**, spécifié et prouvé en **Event-B** (Rodin).

## 2. Contexte académique
- Projet du module **M18 — Projet de Développement de Systèmes Sécurisés** (Master 2I2S, UM5 Rabat), en binôme.
- Soutenance : **fin janvier 2027**. Évaluation : 50 % rapport, 50 % présentation.
- Exigences obligatoires de l'encadrante :
  1. **Avant** : montrer une vulnérabilité ou une menace dans un environnement de test ;
  2. **Après** : mettre en place une contre-mesure ;
  3. **Validation** : prouver par des tests l'efficacité de la contre-mesure.
- Attentes du jury : justifier chaque choix technologique, démarche **DevSecOps / Shift-Left**.

## 3. Critères de réussite
- Les 4 scénarios prioritaires (S1, S2, S3, S6) sont démontrés sur **v0-vulnerable**, corrigés sur **v1-secure**, et validés par des tests chiffrés.
- Le modèle Event-B (M0 → M1 → M2) est entièrement prouvé sous Rodin et relié au code et aux tests.
- Le pipeline CI/CD bloque automatiquement une vulnérabilité critique.
- L'application se lance sur le PC de Mohamedou en suivant le README.
- L'interface a un design distinctif, validé en maquette avant d'être codé.

## 4. Les utilisateurs (5 rôles)
| Rôle | Ce qu'il peut faire |
|---|---|
| **Déclarant** (employé) | Déclarer un incident, suivre et commenter **ses propres** incidents |
| **Analyste SOC (N1)** | Qualifier, traiter et documenter les incidents qui lui sont assignés, dans la limite de son habilitation |
| **Responsable SOC** | Assigner, escalader, rejeter, clôturer ; vue globale ; habilitation la plus haute |
| **Administrateur** | Gérer les comptes, les rôles et les habilitations ; **n'accède pas au contenu des incidents** (séparation des tâches) |
| **Auditeur** | Lire le journal d'audit et vérifier son intégrité ; **aucune modification possible** |

**Niveaux de confidentialité** : Public < Interne < Confidentiel < Secret.
Règle : un utilisateur lit un incident seulement si **son habilitation ≥ la classification de l'incident** (principe « No Read Up »).

**Modèle de contrôle d'accès : hybride RBAC + ABAC.** Le RBAC donne les permissions par rôle ; l'ABAC décide objet par objet (habilitation, propriété, affectation, statut, MFA). Détail et explication pour le jury : `securite/CONTROLE-ACCES.md`.

## 5. Le cycle de vie d'un incident
```
Nouveau ──► Qualifié ──► Assigné ──► En cours ──► Résolu ──► Clôturé
               │
               └──► Rejeté (faux positif)
```
Règles principales (invariants Event-B) :
- un incident « Assigné » ou « En cours » a **toujours** un analyste responsable ;
- seul le Responsable SOC clôture ou rejette ;
- un incident clôturé n'est plus modifiable.

## 6. Parcours principaux
| # | Acteur | Parcours |
|---|---|---|
| P1 | Déclarant | Se connecte → déclare un incident → suit son statut → ajoute un commentaire |
| P2 | Analyste | Voit ses incidents → qualifie (gravité, catégorie, technique MITRE ATT&CK) → traite → résout |
| P3 | Responsable | Voit les nouveaux incidents → assigne ou rejette → suit les délais → clôture |
| P4 | Auditeur | Consulte le journal d'audit → lance la vérification d'intégrité → voit le résultat |
| P5 | Administrateur | Crée un compte → attribue rôle et habilitation → impose la MFA |

## 7. Liste des écrans (MVP)
| ID | Écran | Rôles |
|---|---|---|
| E01 | Connexion (identifiant + mot de passe, puis code MFA) | Tous |
| E02 | Enrôlement MFA (QR code TOTP) | Tous, au premier accès |
| E03 | Tableau de bord (contenu adapté au rôle) | Tous |
| E04 | Liste des incidents (filtres : statut, gravité, classification) | Déclarant (les siens), Analyste, Responsable |
| E05 | Déclaration d'un incident | Déclarant, Analyste, Responsable |
| E06 | Détail d'un incident : informations, chronologie, commentaires, actions selon le statut | Selon rôle et habilitation |
| E07 | Affectation / escalade (fenêtre dans E06) | Responsable |
| E08 | Journal d'audit + vérification d'intégrité | Auditeur |
| E09 | Administration : utilisateurs, rôles, habilitations | Administrateur |
| E10 | Pages système : accès refusé (403), introuvable (404), session expirée | Tous |

## 8. Périmètre
**MVP** : cycle de vie complet, 5 rôles, habilitations, chronologie et commentaires, tableau de bord, journal d'audit chaîné, MFA.

**Lot 2 (seulement si le MVP est validé)** : pièces jointes (avec scénario S7 : upload malveillant), export PDF du rapport d'incident.

**Extension SOC (fin de projet)** : Wazuh détecte une attaque sur la plateforme → webhook → incident créé automatiquement avec la technique MITRE ATT&CK.

**Hors périmètre** : application mobile, interface en arabe, IA.

## 9. Scénarios de sécurité (Avant / Après / Validation)
| # | Menace (v0) | Contre-mesure (v1) | Validation |
|---|---|---|---|
| S1 ★ | IDOR : lecture d'un incident non autorisé en changeant l'identifiant | Contrôle d'accès par objet (rôle + habilitation), dérivé des invariants Event-B | Tests d'autorisation, OWASP ZAP |
| S2 ★ | XSS stockée dans la description d'un incident | Encodage des sorties, CSP, WAF | Charges XSS rejouées sur v0 et v1 |
| S3 ★ | Force brute / bourrage d'identifiants | MFA TOTP, limitation de débit, verrouillage, Argon2id | Hydra en laboratoire, alerte Wazuh |
| S4 | Altération du journal d'audit | Journal en ajout seul, chaîné par hachage SHA-256 | Altération détectée automatiquement |
| S5 | Vol de la base de données | Chiffrement AES-256-GCM des champs sensibles | Données volées illisibles |
| S6 ★ | Dépendance vulnérable | Barrière SCA dans le pipeline CI/CD | Pipeline bloqué (démo en direct) |

★ = prioritaire.

## 10. Contraintes
- **Délai** : environ 11 semaines (10 nov. 2026 → fin janv. 2027).
- **Équipe** : Mohamedou pilote seul le code avec Claude Code ; le binôme relit et contrôle sur GitHub (pull requests).
- **Matériel** : PC Windows 10, 16 Go de RAM, Docker Desktop. Wazuh n'est lancé qu'à la fin.
- **Plateforme** : web, écran d'ordinateur d'abord, interface en français.
- **Budget** : 0 € (outils gratuits et open source).
