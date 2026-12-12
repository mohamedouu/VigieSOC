# ÉTAT DE L'ART — Outils de gestion des incidents de sécurité

> Version 1.0 — 12 décembre 2026. Demandé par l'encadrante : comparer VigieSOC à des outils existants, identifier leurs faiblesses et corriger au moins une faiblesse de chaque outil dans VigieSOC.

## 1. Outils retenus et raison du choix
| Outil | Éditeur | Type | Pourquoi cet outil |
|---|---|---|---|
| **TheHive 5** | StrangeBee (France) | Commercial, avec une licence « Community » gratuite | Le plus connu des SOC ; référence de la gestion de cas |
| **DFIR-IRIS** | Communauté open source | Open source (LGPL-3.0) | Principale alternative libre depuis que TheHive est devenu commercial |
| **RTIR** (Request Tracker for Incident Response) | Best Practical | Open source | Outil historique des CERT et CSIRT, construit sur un système de tickets |

Les trois outils couvrent trois profils différents : un produit commercial, un projet libre récent et un outil historique.

## 2. Présentation de chaque outil

### 2.1 TheHive 5
- **Fonctionnalités** : gestion de cas, alertes, observables (indicateurs), tâches, modèles de cas ; synchronisation avec MISP ; analyseurs automatiques via Cortex.
- **Faiblesses relevées** :
  - **F1 — Version gratuite limitée** : avec la licence par défaut, TheHive est gratuit pour **2 utilisateurs et 1 organisation** ; depuis la version 5.3, sans licence Community demandée, l'interface passe en **lecture seule**.
  - **F2 — Compte administrateur par défaut** : la documentation d'installation fournit un compte administrateur avec un mot de passe connu, à changer manuellement.
  - TheHive 3 et 4 (anciennes versions libres) ne sont plus maintenues ni distribuées.

### 2.2 DFIR-IRIS
- **Fonctionnalités** : plateforme web collaborative pour les enquêtes ; cas, chronologies, preuves, tâches ; enrichissement des indicateurs avec MISP, VirusTotal, Splunk et webhooks.
- **Faiblesses relevées** :
  - **F3 — Sécurisation à la charge de l'équipe** : le durcissement et la sauvegarde demandent un effort d'exploitation ; beaucoup d'équipes installent l'outil avec les réglages par défaut et une interface web exposée, alors qu'il contient les informations les plus sensibles de l'équipe de sécurité.

### 2.3 RTIR
- **Fonctionnalités** : flux de travail conçu pour les CSIRT, avec des files séparées pour le tri des signalements, le traitement des incidents, les enquêtes et les contre-mesures ; réception des signalements par e-mail.
- **Faiblesses relevées** :
  - **F4 — Outil de tickets généraliste** : il couvre le suivi de tickets classique, mais demande beaucoup de personnalisation pour les besoins d'un SOC ; aucune aide à la qualification n'est fournie.
  - Technologie ancienne (Perl, Apache avec mod_perl).

## 3. Faiblesses corrigées dans VigieSOC
| Outil | Faiblesse | Correction dans VigieSOC | Exigence |
|---|---|---|---|
| TheHive 5 | F1 — Version gratuite limitée à 2 utilisateurs, licence obligatoire | Plateforme libre, **sans limite d'utilisateurs ni licence** | Contrainte budget 0 € |
| TheHive 5 | F2 — Compte administrateur par défaut avec mot de passe connu | **Sécurité par défaut** : aucun compte ni mot de passe par défaut ; premier administrateur créé au premier lancement, MFA obligatoire | ES-19, ES-02 |
| DFIR-IRIS | F3 — Durcissement laissé à l'équipe, interface souvent exposée | **Déploiement sécurisé fourni** : WAF devant l'application, réseau segmenté, conteneurs non-root, TLS, en-têtes de sécurité | ES-09, ES-14, ES-15, ES-16 |
| RTIR | F4 — Tickets généralistes, pas d'aide à la qualification | **Pré-qualification fondée sur des normes** (ENISA, NIST/CISA, MITRE ATT&CK), expliquée et validée par l'Analyste | BF-26, BF-27, RG-15 |

## 4. Fonctionnalités reprises des outils existants
| Fonctionnalité | Inspirée de | Dans VigieSOC |
|---|---|---|
| Indicateurs de compromission (observables) | TheHive, DFIR-IRIS | Classe `Indicateur` |
| Chronologie de l'incident | DFIR-IRIS | Classe `EvenementChronologie` (BF-16) |
| Tri des signalements avant traitement | RTIR | Statut NOUVEAU → QUALIFIÉ (BF-09) |
| Association de techniques d'attaque | TheHive | MITRE ATT&CK (BF-09) |

## 5. Ce que VigieSOC apporte en plus
- **Contrôle d'accès par niveau de secret (ABAC) prouvé en Event-B** : à notre connaissance, aucun des trois outils ne publie de preuve formelle de ses règles d'accès.
- **Demande de modification tracée** (BF-23 à BF-25) : le déclarant corrige son incident sans effacer la déclaration d'origine.
- **Journal d'audit chaîné par hachage** (ES-12) : toute altération est détectée.

## 6. Limites assumées
Les fonctions avancées de ces outils (automatisation de type SOAR, analyseurs Cortex, connecteurs vers de nombreux services) ne sont pas reprises : elles demandent des années de développement. Elles figurent dans les perspectives du rapport.

## Sources
- StrangeBee, documentation TheHive : « Activate a license » (docs.strangebee.com/thehive/setup/installation/license/) ; « About licenses » (docs.strangebee.com/thehive/installation/licenses/about-licenses/) ; blog TheHive Project 2025 (fin des versions 3 et 4).
- DFIR-IRIS : dépôt iris-web (github.com/dfir-iris/iris-web) ; guide de déploiement NHI Mgmt Group (nhimg.org/dfir-iris-guide) ; LinuxLinks.
- Best Practical, RTIR (bestpractical.com/rtir) ; SANS Internet Storm Center, diary 23099 ; UIT, « RTIR for incident management ».
