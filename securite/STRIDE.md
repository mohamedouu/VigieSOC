# Modèle de menaces STRIDE — VigieSOC

> Version 1.1 — 30 décembre 2026 (point T5). Version 1 — 28 décembre 2026. Aligné sur le cahier des charges v1.4, `CONTROLE-ACCES.md` v2.1 et `docs/ARCHITECTURE.md` v0.2.
> Ce document répond à la question : **d'où viennent nos exigences de sécurité ES-01 à ES-20 ?**

## 1. Pourquoi un modèle de menaces ?
Une **menace** (threat) est quelque chose de mauvais qui peut arriver au système. Une **contre-mesure** (countermeasure) l'empêche, la limite ou la détecte. Sans modèle de menaces, on ajoute des protections au hasard : on en oublie, et on ne sait pas justifier celles que l'on a.

**STRIDE** est une méthode créée chez Microsoft. Chaque lettre est une famille de menaces, et chaque famille attaque une propriété de sécurité :

| Lettre | Menace | Propriété attaquée | Exemple dans VigieSOC |
|---|---|---|---|
| **S** | Spoofing (usurpation d'identité) | Authentification | Se connecter avec le compte d'un analyste |
| **T** | Tampering (altération) | Intégrité | Modifier une ligne du journal d'audit |
| **R** | Repudiation (répudiation) | Non-répudiation | « Ce n'est pas moi qui ai clôturé cet incident » |
| **I** | Information Disclosure (divulgation d'information) | Confidentialité | Lire un incident non autorisé |
| **D** | Denial of Service (déni de service) | Disponibilité | Saturer la page de connexion |
| **E** | Elevation of Privilege (élévation de privilèges) | Autorisation | Un Déclarant qui exécute une action de Responsable |

## 2. Démarche
1. Dessiner le système : diagramme de flux de données (Data Flow Diagram, DFD) et frontières de confiance.
2. Appliquer STRIDE à **chaque élément** du diagramme (STRIDE per Element).
3. Évaluer le risque : **probabilité × impact**, chacun de 1 (faible) à 3 (fort). Risque 6 ou 9 = élevé ; 3 ou 4 = moyen ; 1 ou 2 = faible.
4. Relier chaque menace à une exigence (ES), à une règle de gestion (RG) et à un scénario (S1 à S6).
5. Écrire honnêtement le **risque résiduel** (residual risk) : ce qui reste après la contre-mesure.

## 3. Ce que l'on protège (Assets — biens sensibles)
| Bien | Pourquoi il est sensible |
|---|---|
| Contenu des incidents (description, indicateurs, analyse) | Un attaquant y apprend ce que l'organisation a détecté, et ce qu'elle n'a pas vu |
| Comptes, mots de passe, secrets TOTP, sessions | Ils ouvrent l'accès à tout le reste |
| Rôles et habilitations | Les modifier donne accès aux incidents « Secret » |
| Journal d'audit | C'est la preuve de qui a fait quoi |
| Cycle de vie des incidents | Un incident clôturé à tort n'est plus traité |

## 4. Diagramme de flux de données et frontières de confiance
Une **frontière de confiance** (trust boundary) est un endroit où les données passent d'une zone moins sûre à une zone plus sûre : c'est là que l'on contrôle tout.

```mermaid
flowchart LR
  U["E1 - Utilisateur<br/>(navigateur)"]
  subgraph FRONT["Frontière 1 : réseau front"]
    N(["P1 - Nginx + ModSecurity"])
  end
  subgraph APP["Frontière 2 : zone applicative (réseau back)"]
    X(["P2 - Frontend Next.js"])
    B(["P3 - Backend Spring Boot"])
  end
  subgraph DATA["Frontière 3 : réseau data (interne)"]
    D1[("D1 - schéma app<br/>incidents, comptes")]
    D2[("D2 - schéma audit<br/>journal chaîné")]
  end
  W["E2 - Wazuh<br/>(phase finale)"]
  U -- "F1 : HTTPS" --> N
  N -- "F2 : pages" --> X
  N -- "F2 : /api" --> B
  X -- "F3 : appels API" --> B
  B -- "F4 : JDBC" --> D1
  B -- "F5 : ajout seul" --> D2
  W -. "F6 : webhook signé" .-> B
```

### Familles STRIDE à examiner selon l'élément
| Élément | S | T | R | I | D | E |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Entités externes : E1, E2 | ✔ | | ✔ | | | |
| Processus : P1, P2, P3 | ✔ | ✔ | ✔ | ✔ | ✔ | ✔ |
| Stockages : D1, D2 | | ✔ | ✔ (journal) | ✔ | ✔ | |
| Flux : F1 à F6 | | ✔ | | ✔ | ✔ | |

## 5. Les menaces
P = probabilité, I = impact, R = risque (P × I) **avant** contre-mesure.

### S — Spoofing (usurpation d'identité)
| ID | Menace | Élément | P | I | R | Contre-mesures | Scénario | Risque résiduel |
|---|---|---|:-:|:-:|:-:|---|---|---|
| M01 | Force brute ou réutilisation de mots de passe volés sur la connexion ; compte par défaut | E1, P3 | 3 | 3 | **9** | ES-01, ES-02, ES-03, ES-15, ES-19 | **S3** | Hameçonnage du code TOTP en temps réel (le TOTP n'est pas résistant à l'hameçonnage) |
| M02 | Vol ou fixation de session | E1, F1 | 2 | 3 | **6** | ES-04, ES-07, ES-09 | — | Poste de l'utilisateur déjà infecté |
| M03 | CSRF : une page piégée envoie une action au nom de l'utilisateur connecté | E1, P3 | 2 | 2 | 4 | ES-08, ES-04 (SameSite) | — | Faible |
| M04 | Fausse alerte envoyée au webhook (phase finale) | E2, F6 | 1 | 2 | 2 | Signature HMAC, horodatage contre le rejeu | — | Vol de la clé HMAC |

### T — Tampering (altération)
| ID | Menace | Élément | P | I | R | Contre-mesures | Scénario | Risque résiduel |
|---|---|---|:-:|:-:|:-:|---|---|---|
| M05 | XSS stockée : un script dans la description s'exécute chez l'analyste | P2, D1 | 3 | 3 | **9** | ES-06, ES-07, ES-15 | **S2** | Faille dans une bibliothèque d'affichage |
| M06 | Injection SQL dans un filtre ou une recherche | P3, D1 | 2 | 3 | **6** | ES-06 (requêtes paramétrées), ES-15 | — | Faible |
| M07 | Modification ou suppression d'une ligne du journal d'audit | D2, F5 | 2 | 3 | **6** | ES-12 | **S4** | Administrateur de la base qui réécrit toute la chaîne : voir point T1 (§ 7) |
| M08 | Contournement du cycle de vie (ex. rouvrir un incident clôturé, clôturer sans résoudre) | P3 | 2 | 2 | 4 | RG-01, RG-02, RG-03, RG-18 ; garde vérifiée côté serveur | — | Différence entre le modèle prouvé et le code : couverte par les tests |
| M09 | Modification discrète de la déclaration d'origine | P3, D1 | 2 | 2 | 4 | RG-10 à RG-14, ES-20 | — | Faible |

### R — Repudiation (répudiation)
| ID | Menace | Élément | P | I | R | Contre-mesures | Scénario | Risque résiduel |
|---|---|---|:-:|:-:|:-:|---|---|---|
| M10 | Un utilisateur nie une action (qualification, clôture, refus d'une demande) | E1, P3 | 2 | 2 | 4 | ES-12, ES-20, BF-16, comptes nominatifs avec MFA (ES-02) | S4 | Compte partagé volontairement entre deux personnes |
| M11 | Fausses lignes injectées dans les journaux par une saisie contenant des retours à la ligne | P3, D2 | 1 | 2 | 2 | ES-06 (validation), journal structuré en colonnes | — | Faible |

### I — Information Disclosure (divulgation d'information)
| ID | Menace | Élément | P | I | R | Contre-mesures | Scénario | Risque résiduel |
|---|---|---|:-:|:-:|:-:|---|---|---|
| M12 | IDOR : lire un incident non autorisé en changeant son identifiant | P3, D1 | 3 | 3 | **9** | ES-05 ; RG-04, RG-05, RG-09, RG-17 | **S1** | Règle oubliée sur un nouveau point d'accès : refus par défaut + matrice de tests |
| M13 | Vol de la base ou d'une sauvegarde | D1 | 2 | 3 | **6** | ES-10, ES-11, ES-16 (réseau isolé) | **S5** | Serveur backend compromis : l'attaquant a aussi la clé |
| M14 | Interception du trafic | F1 | 1 | 3 | 3 | ES-09, ES-14 (HSTS) | — | Trafic interne entre conteneurs en HTTP, sur des réseaux Docker isolés (accepté) |
| M15 | Fuite par les messages d'erreur ; deviner quels comptes existent | P3 | 2 | 2 | 4 | ES-13, ES-03 (message générique, durée de réponse constante) | — | Faible |
| M16 | Deviner qu'un incident existe grâce au code de réponse (403 ou 404) | P3 | 2 | 1 | 2 | Identifiants UUID ; voir point T4 (§ 7) | S1 | Faible |
| M17 | Secret (mot de passe, clé) publié dans Git | Code source | 2 | 3 | **6** | ES-11 ; ES-17 en phase finale | S6 | Secret déjà publié : il faut le changer, pas seulement le supprimer |

### D — Denial of Service (déni de service)
| ID | Menace | Élément | P | I | R | Contre-mesures | Scénario | Risque résiduel |
|---|---|---|:-:|:-:|:-:|---|---|---|
| M18 | Saturation de l'application par un grand nombre de requêtes | P1, P3, F1 | 2 | 2 | 4 | Limitation de débit dans Nginx, ES-15 | — | Attaque distribuée : non traitée (haute disponibilité hors périmètre) |
| M19 | Verrouillage abusif : un attaquant bloque un analyste en faisant 5 essais faux exprès | P3 | 2 | 2 | 4 | Verrouillage limité à 15 min, limitation par adresse IP | S3 | Voir point T3 (§ 7) |

### E — Elevation of Privilege (élévation de privilèges)
| ID | Menace | Élément | P | I | R | Contre-mesures | Scénario | Risque résiduel |
|---|---|---|:-:|:-:|:-:|---|---|---|
| M20 | Appeler directement l'API d'une action réservée à un autre rôle | P3 | 3 | 3 | **9** | ES-05 : permission vérifiée côté serveur, refus par défaut et journalisé | S1 | Permission oubliée : matrice de tests rôle × action |
| M21 | Un Administrateur augmente ses propres droits | P3 | 2 | 3 | **6** | RG-08, ES-18 | — | Voir M22 |
| M22 | Un Administrateur crée un second compte « Analyste, Secret » pour lire les incidents | P3 | 1 | 3 | 3 | ES-18, journal d'audit lu par l'Auditeur | — | Voir point T2 (§ 7) |
| M23 | Dépendance ou image Docker vulnérable qui donne le contrôle du conteneur | P1, P2, P3 | 2 | 3 | **6** | ES-16 (non-root, réseaux séparés) ; ES-17 en phase finale | S6 | Faille encore inconnue (zero-day) |
| M24 | Valider son propre travail (clôturer un incident qu'on a déclaré ou résolu, accepter sa demande) | P3 | 2 | 2 | 4 | RG-07, RG-12, ES-18 | — | Entente entre deux personnes |

## 6. Traçabilité

### Menaces élevées → scénarios démontrés
| Scénario | Menaces | Pourquoi ce scénario |
|---|---|---|
| **S1 ★** IDOR | M12 (9), M20 (9) | Risque maximal, et raison d'être du modèle RBAC + ABAC |
| **S2 ★** XSS stockée | M05 (9) | Risque maximal : l'attaquant écrit, l'analyste est la victime |
| **S3 ★** Force brute | M01 (9) | Risque maximal : la connexion est la porte d'entrée |
| **S4** Journal altéré | M07 (6), M10 | Sans journal fiable, aucune preuve |
| **S5** Vol de base | M13 (6) | Dernière ligne de défense |
| **S6** Chaîne logicielle (phase finale) | M17 (6), M23 (6) | Démontré avec le pipeline |

👉 Les trois scénarios prioritaires couvrent **les quatre menaces de risque 9**. Les autres menaces élevées (M02, M06, M21) sont vérifiées par des tests automatisés.

### Exigences → menaces (aucune exigence sans menace)
| ES | Menaces | ES | Menaces |
|---|---|---|---|
| ES-01 | M01 | ES-11 | M13, M17 |
| ES-02 | M01, M10 | ES-12 | M07, M10 |
| ES-03 | M01, M15 | ES-13 | M15 |
| ES-04 | M02, M03 | ES-14 | M14 |
| ES-05 | M12, M20 | ES-15 | M01, M05, M06, M18 |
| ES-06 | M05, M06, M11 | ES-16 | M13, M23 |
| ES-07 | M02, M05 | ES-17 | M17, M23 |
| ES-08 | M03 | ES-18 | M21, M22, M24 |
| ES-09 | M02, M14 | ES-19 | M01 |
| ES-10 | M13 | ES-20 | M09, M10 |

## 7. Limites révélées par l'analyse et choix retenus
Règle suivie : **la solution la plus simple qui respecte le cahier des charges**. Une limite connue et écrite vaut mieux qu'une protection compliquée et mal maîtrisée.

| # | Constat | Choix retenu |
|---|---|---|
| **T1** | Le chaînage SHA-256 (ES-12) détecte une ligne modifiée ou supprimée au milieu. Il ne détecte pas un administrateur de la base qui recalcule toute la chaîne, ni la suppression des dernières lignes | **SHA-256 conservé.** L'application n'a que le droit d'ajouter et de lire. Amélioration possible : une empreinte avec clé (HMAC) gardée hors de la base |
| **T2** | RG-08 empêche l'Administrateur de changer ses propres droits, mais pas de créer un compte complice | Création de compte et changement de rôle ou d'habilitation sont inscrits dans le journal, lu par l'Auditeur : la menace est **détectée** |
| **T3** | Le verrouillage protège de la force brute, mais permet de bloquer un collègue | Verrouillage court (15 min) et limitation par adresse IP dans Nginx |
| **T4** | Répondre 403 sur un incident interdit révèle qu'il existe | Répondre **404** en lecture d'un incident non autorisé, et journaliser le refus |
| **T5** | Un Administrateur peut réinitialiser le compte d'un analyste (BF-28) et se connecter à sa place | La réinitialisation est inscrite dans le journal, lu par l'Auditeur, et l'analyste s'en aperçoit : son mot de passe ne fonctionne plus. La menace est **détectée**, pas empêchée |

**Vocabulaire à utiliser devant le jury :** le journal n'est pas « impossible à modifier ». Il est **tamper-evident** (toute altération est détectable).

## 8. Limites de l'analyse
- Les notes P et I sont une estimation de l'équipe, pas une mesure statistique.
- Hors périmètre : sécurité physique du poste, système Windows hôte, attaques distribuées, ingénierie sociale en dehors de l'application.
- Le modèle est à relire à chaque nouveau composant (pièces jointes du lot 2, Wazuh en phase finale).

## 9. Sources
- Microsoft, *Threat Modeling Tool* et STRIDE par élément : https://learn.microsoft.com/en-us/azure/security/develop/threat-modeling-tool
- OWASP, *Threat Modeling Cheat Sheet* : https://cheatsheetseries.owasp.org/cheatsheets/Threat_Modeling_Cheat_Sheet.html
- OWASP Top 10:2025 et OWASP ASVS 5.0.0 : références détaillées dans le cahier des charges, § 5.1.
