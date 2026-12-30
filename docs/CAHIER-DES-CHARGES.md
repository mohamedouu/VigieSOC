# CAHIER DES CHARGES — VigieSOC

> Phase 1. Version 1.5 — 30 décembre 2026 (deux manques trouvés pendant le développement du backend : RG-12 étendue à l'analyste qui ne peut plus répondre ; BF-28, réinitialisation d'un compte par l'Administrateur).
> Version 1.4 — 30 décembre 2026 (oublis trouvés par le modèle Event-B : RG-07 étendue à celui qui a résolu l'incident ; RG-19 sur le changement de rôle ou d'habilitation ; répartition précise des règles entre preuve et tests).
> Version 1.3 — 12 décembre 2026 (revue de cohérence : qualification par l'Analyste ou le Responsable, affectation selon l'habilitation (RG-17), pas de clôture ni de rejet avec une demande en attente (RG-18), incidents « Secret » traités par un Analyste habilité, nature déclarée conservée, références OWASP ASVS 5.0 et Top 10:2025, découpage Event-B unique).
> Version 1.2 — 12 décembre 2026 (retours de l'encadrante : demande de modification, pré-qualification fondée sur des normes internationales, état de l'art, report de DevSecOps et de Wazuh en phase finale).
> Version 1.1 — 29 novembre 2026 (correction des règles RG-04 et RG-05).
> Projet M18 « Projet de Développement de Systèmes Sécurisés », Master 2I2S, Université Mohammed V de Rabat.

## 1. Contexte et problématique
Dans beaucoup d'organisations, les incidents de cybersécurité (compte compromis, poste infecté, hameçonnage, fuite de données) sont suivis par e-mail ou dans des tableurs. Il n'y a alors ni confidentialité, ni traçabilité, ni processus garanti.

Or les informations d'un incident sont très sensibles : un attaquant qui y accède sait ce que l'organisation a détecté et ce qu'elle n'a pas vu.

**Problématique :** comment concevoir et développer une plateforme de gestion des incidents qui garantit la confidentialité des informations, la traçabilité des opérations et la conformité du cycle de vie, et dont la sécurité est **démontrée** par des tests et par une spécification formelle ?

Détail des motivations : `docs/COMPREHENSION.md`. Comparaison avec les outils existants : `docs/ETAT-DE-L-ART.md`.

## 2. Objectifs
| # | Objectif | Mesure de réussite |
|---|---|---|
| O1 | Gérer le cycle de vie complet d'un incident | Toutes les transitions autorisées fonctionnent ; les transitions interdites sont refusées |
| O2 | Protéger l'accès aux incidents | Modèle RBAC + ABAC appliqué côté serveur et couvert par des tests |
| O3 | Tracer chaque action | Journal d'audit infalsifiable ; toute altération est détectée ; toute correction d'un incident garde l'ancienne valeur |
| O4 | Prouver la conformité du cycle de vie | Modèle Event-B : 100 % des obligations de preuve déchargées sous Rodin |
| O5 | Démontrer l'efficacité des contre-mesures | Chaque attaque réussit sur v0 et échoue sur v1 |
| O6 | Aider l'Analyste à qualifier les incidents selon des normes internationales | Une proposition de qualification est calculée pour chaque incident déclaré ; chaque proposition indique la règle appliquée ; l'Analyste la valide ou la corrige |
| O7 | Intégrer la sécurité dans la chaîne de livraison (DevSecOps) — **phase finale, si le temps le permet** | Le pipeline bloque une vulnérabilité critique |

## 3. Acteurs
| Acteur | Description | Habilitation typique |
|---|---|---|
| **Déclarant** | Employé qui signale un incident, suit les siens et demande leur correction | Interne |
| **Analyste SOC (N1)** | Trie les nouveaux incidents (valide ou corrige la qualification proposée) ; traite les incidents qui lui sont assignés et leurs demandes de modification | Confidentiel (Secret pour les analystes habilités par l'Administrateur) |
| **Responsable SOC** | Assigne, rejette, clôture ; peut valider ou corriger une qualification ; seul à classer un incident « Secret » ; traite les demandes de modification des incidents non assignés ; supervise les délais. Il ne traite pas lui-même les incidents (séparation des tâches) | Secret |
| **Administrateur** | Gère les comptes, les rôles et les habilitations ; ne lit aucun incident | — |
| **Auditeur** | Consulte le journal d'audit et vérifie son intégrité ; ne modifie rien | — |
| **Wazuh** (système externe, extension de phase finale) | Envoie une alerte qui crée automatiquement un incident ; cet incident n'a pas de déclarant | — |

## 4. Besoins fonctionnels
Priorité : **M** = indispensable (MVP), **S** = souhaitable (lot 2), **E** = extension de phase finale.

### 4.1 Authentification et comptes
| ID | Besoin | Priorité |
|---|---|---|
| BF-01 | Se connecter avec un identifiant et un mot de passe | M |
| BF-02 | Valider un second facteur TOTP (MFA) à chaque connexion | M |
| BF-03 | Enrôler la MFA au premier accès (QR code) | M |
| BF-04 | Se déconnecter ; la session expire après une période d'inactivité | M |
| BF-05 | L'Administrateur crée, modifie, désactive un compte et attribue rôle et habilitation | M |
| BF-28 | L'Administrateur réinitialise le compte d'un utilisateur qui a perdu son mot de passe ou son téléphone : nouveau mot de passe temporaire, MFA à enrôler de nouveau, sessions ouvertes fermées ; l'action est journalisée. Il ne réinitialise pas son propre compte | M |

### 4.2 Gestion des incidents
| ID | Besoin | Priorité |
|---|---|---|
| BF-06 | Déclarer un incident : titre, description, nature de l'incident (réponse à Q1, conservée telle quelle), éléments techniques et réponses aux questions d'impact Q2 et Q3 (§ 4.5) | M |
| BF-07 | Lister les incidents avec filtres (statut, gravité, classification, catégorie) et recherche | M |
| BF-08 | Consulter le détail d'un incident : informations, chronologie, commentaires, demandes de modification | M |
| BF-09 | Qualifier un incident (tri) : un Analyste habilité ou le Responsable SOC valide ou corrige la proposition automatique (catégorie ENISA, gravité, classification, technique MITRE ATT&CK) ; toute correction est justifiée | M |
| BF-10 | Assigner un incident à un analyste dont l'habilitation est suffisante (RG-17) ; le réassigner | M |
| BF-11 | Rejeter un incident (faux positif) avec un motif | M |
| BF-12 | Passer un incident « En cours », puis le marquer « Résolu » avec un compte rendu | M |
| BF-13 | Escalader un incident au Responsable SOC | M |
| BF-14 | Clôturer un incident résolu | M |
| BF-15 | Ajouter un commentaire à un incident | M |
| BF-16 | Enregistrer automatiquement chaque action dans la chronologie de l'incident | M |
| BF-17 | Joindre des pièces (journaux, captures) à un incident | S |
| BF-18 | Exporter le rapport d'un incident en PDF | S |

### 4.3 Demande de modification d'un incident
Le Déclarant peut se tromper ou oublier une information. Il ne modifie jamais directement son incident : il soumet une **demande de modification**, validée par le SOC. Ainsi, l'analyse déjà commencée n'est pas faussée et la déclaration d'origine reste prouvable.

| ID | Besoin | Priorité |
|---|---|---|
| BF-23 | Le Déclarant demande la modification d'un de ses incidents : il choisit le champ, écrit la nouvelle valeur et une justification | M |
| BF-24 | L'Analyste assigné (ou le Responsable SOC dans les cas prévus par RG-12) accepte ou refuse la demande ; un refus est motivé | M |
| BF-25 | Consulter l'historique des demandes d'un incident (valeurs avant / après, décision, motif) | M |

**Déroulement :**
1. Le Déclarant ouvre son incident et clique sur « Demander une modification ».
2. Il choisit le champ (titre, description…), écrit la nouvelle valeur et une justification (par exemple : « j'ai oublié de dire que le PC redémarre seul »).
3. L'Analyste assigné, ou le Responsable si personne n'est assigné (ou si l'analyste assigné est lui-même le demandeur, ou ne peut plus répondre), accepte ou refuse avec un motif.
4. Si la demande est acceptée, la nouvelle valeur s'applique. L'ancienne valeur reste visible dans la chronologie, et tout est inscrit dans le journal d'audit.
5. Tant qu'une demande est en attente, l'incident ne peut être ni clôturé ni rejeté (RG-18) : le déclarant reçoit toujours une réponse.

### 4.4 Supervision et audit
| ID | Besoin | Priorité |
|---|---|---|
| BF-19 | Tableau de bord adapté au rôle : incidents par statut et gravité, délais de traitement | M |
| BF-20 | Consulter le journal d'audit (qui, quoi, quand, résultat) | M |
| BF-21 | Lancer la vérification d'intégrité du journal d'audit et voir le résultat | M |
| BF-22 | Créer automatiquement un incident à partir d'une alerte Wazuh, avec sa catégorie et sa technique MITRE ATT&CK proposées ; l'Analyste renseigne les impacts puis valide | E |

### 4.5 Pré-qualification automatique fondée sur des normes internationales
À la déclaration, la plateforme calcule une **proposition de qualification**. Ce n'est qu'une aide : l'Analyste garde le contrôle et valide ou corrige chaque élément (RG-15).

| ID | Besoin | Priorité |
|---|---|---|
| BF-26 | Calculer une proposition de qualification (catégorie, gravité, classification, technique ATT&CK) à partir des réponses du déclarant, en indiquant la règle appliquée | M |
| BF-27 | Recalculer la proposition quand l'Analyste renseigne la récupérabilité, ou quand une demande de modification acceptée change une réponse d'impact | M |

#### a) Normes retenues
| Élément | Norme | Utilisation |
|---|---|---|
| Catégorie | **ENISA — Reference Incident Classification Taxonomy** (2018) | Les 11 classes de la taxonomie remplacent la liste de catégories maison |
| Gravité | Critères d'impact **NIST SP 800-61**, repris par les consignes de notification de la **CISA** : impact fonctionnel, impact sur l'information, récupérabilité | Questions posées au déclarant et à l'Analyste |
| Échelle de priorité | Échelle de sévérité **CISA NCISS** (Baseline → Emergency) | Modèle de notre échelle à 5 niveaux (Info → Critique) |
| Technique d'attaque | **MITRE ATT&CK** | Technique proposée selon la catégorie |

#### b) Questions et correspondance avec les normes
| Question (en mots simples) | Qui répond | Réponses possibles | Norme |
|---|---|---|---|
| Q1. Que s'est-il passé ? | Déclarant | Une réponse par classe ENISA (tableau c) ; conservée comme « nature déclarée », distincte de la catégorie validée | ENISA |
| Q2. Pouvez-vous encore travailler normalement ? | Déclarant | AUCUN impact · FAIBLE (gêne, travail possible) · IMPORTANT (service non critique fortement perturbé ou arrêté) · CRITIQUE (service critique fortement perturbé ou arrêté) | CISA *Functional Impact* (8 niveaux regroupés en 4) |
| Q3. Des données ont-elles été vues, volées, modifiées ou détruites ? | Déclarant | AUCUNE · SUSPECTÉ (non confirmé) · DONNÉES PERSONNELLES · DONNÉES INTERNES SENSIBLES · IDENTIFIANTS D'ADMINISTRATION · DESTRUCTION | CISA *Information Impact* |
| Q4. Combien de temps et de moyens pour revenir à la normale ? | Analyste | RÉGULIÈRE (moyens existants) · AVEC RENFORT · ÉTENDUE (délai imprévisible, aide extérieure) · IMPOSSIBLE | CISA *Recoverability* |

#### c) Catégories ENISA et technique ATT&CK proposée
| Réponse du déclarant à Q1 | Classe ENISA | Technique ATT&CK proposée |
|---|---|---|
| E-mail, message ou faux site frauduleux | Fraud | T1566 Phishing |
| Virus, logiciel suspect, fichiers chiffrés | Malicious Code | T1204 User Execution (T1486 Data Encrypted for Impact si fichiers chiffrés) |
| Compte utilisé par quelqu'un d'autre, accès non autorisé | Intrusions | T1078 Valid Accounts |
| Nombreuses tentatives de connexion suspectes | Intrusion Attempts | T1110 Brute Force |
| Service ou site inaccessible | Availability | T1498 Network Denial of Service |
| Données consultées ou modifiées sans autorisation | Information Content Security | — (choix de l'Analyste) |
| Scan, collecte d'informations, appel suspect | Information Gathering | T1595 Active Scanning |
| Faille ou mauvaise configuration découverte | Vulnerable | — |
| Spam ou contenu abusif | Abusive Content | — |
| Autre / je ne sais pas | Other | — |
| (réservé au SOC) Exercice ou test | Test | — |

#### d) Règles de gravité (G7 est prioritaire ; sinon, la plus haute de G1 à G6 s'applique)
| Règle | Condition | Gravité proposée |
|---|---|---|
| G1 | Q2 = CRITIQUE | CRITIQUE |
| G2 | Q3 = IDENTIFIANTS D'ADMINISTRATION ou DESTRUCTION | CRITIQUE |
| G3 | Q4 = IMPOSSIBLE | CRITIQUE |
| G4 | Q2 = IMPORTANT, ou Q3 = DONNÉES PERSONNELLES ou DONNÉES INTERNES SENSIBLES, ou Q4 = ÉTENDUE | ÉLEVÉE |
| G5 | Q2 = FAIBLE, ou Q3 = SUSPECTÉ, ou catégorie Intrusions ou Malicious Code | MOYENNE |
| G6 | Aucune règle ci-dessus | FAIBLE |
| G7 | Catégorie Test (exercice ; choisie seulement par le SOC) — exception prioritaire sur G1 à G6 | INFO |

#### e) Règles de classification
| Règle | Condition | Classification proposée |
|---|---|---|
| C1 | Q3 ≠ AUCUNE | CONFIDENTIEL |
| C2 | Q3 = AUCUNE et Q2 ∈ {AUCUN, FAIBLE} | INTERNE |
| C3 | Tous les autres cas | CONFIDENTIEL (cohérent avec RG-09) |
| C4 | — | SECRET et PUBLIC ne sont **jamais** proposés automatiquement (RG-16) |

### 4.6 Règles de gestion
| ID | Règle |
|---|---|
| RG-01 | Cycle de vie : Nouveau → Qualifié → Assigné → En cours → Résolu → Clôturé ; Qualifié → Rejeté. Aucune autre transition. |
| RG-02 | Un incident « Assigné » ou « En cours » a toujours exactement un analyste responsable. |
| RG-03 | Un incident « Clôturé » ou « Rejeté » n'est plus modifiable. |
| RG-04 | Un utilisateur n'accède à un incident que si son habilitation ≥ la classification de l'incident (seule exception : RG-05). |
| RG-05 | Un Déclarant n'accède qu'aux incidents qu'il a déclarés. Pour ses propres incidents, il peut toujours consulter le statut et les informations qu'il a lui-même fournies, quelle que soit la classification ; les éléments ajoutés par le SOC (qualification, indicateurs, analyse, commentaires des analystes) restent soumis à RG-04. |
| RG-06 | Un Analyste ne passe en cours, ne résout, n'escalade et ne traite les demandes de modification que pour les incidents qui lui sont assignés. Exception : tout Analyste dont l'habilitation est suffisante peut qualifier un incident « Nouveau » (tri, RG-15). |
| RG-07 | Un Responsable ne clôture pas un incident qu'il a lui-même déclaré, ni un incident qu'il a lui-même résolu (cas d'un Analyste promu Responsable). |
| RG-08 | Un Administrateur ne modifie ni son propre rôle ni sa propre habilitation. |
| RG-09 | Un incident non encore qualifié est traité comme « Confidentiel » par défaut. |
| RG-10 | Le Déclarant ne modifie jamais directement un incident : toute correction passe par une demande de modification. |
| RG-11 | Une demande ne concerne qu'un incident déclaré par le demandeur (jamais un incident créé par Wazuh) et que les informations qu'il a lui-même fournies (titre, description, nature déclarée, éléments techniques, réponses Q2 et Q3). |
| RG-12 | Une demande est traitée par l'Analyste assigné. Elle est traitée par un Responsable SOC si aucun analyste n'est assigné, si l'analyste assigné est lui-même le demandeur, ou s'il ne peut plus répondre (compte désactivé, rôle ou habilitation devenus insuffisants). Celui qui décide n'est jamais celui qui demande. |
| RG-13 | Aucune demande sur un incident Clôturé ou Rejeté ; un incident a au plus une demande en attente à la fois. |
| RG-14 | Une demande acceptée conserve l'ancienne valeur dans la chronologie ; un refus est toujours motivé, et le motif est visible par le déclarant. |
| RG-15 | La qualification automatique est une proposition : l'incident ne passe à « Qualifié » qu'après validation par un Analyste dont l'habilitation est suffisante ou par un Responsable SOC ; toute correction de la proposition est justifiée et journalisée. |
| RG-16 | La classification SECRET n'est jamais proposée automatiquement : seul le Responsable SOC peut classer un incident « Secret ». |
| RG-17 | Un incident n'est assigné qu'à un Analyste dont l'habilitation est ≥ à sa classification. Si un incident assigné est reclassé au-dessus de l'habilitation de son analyste, il est réassigné dans la même action. |
| RG-18 | Un incident ne peut être ni clôturé ni rejeté tant qu'une demande de modification est en attente. |
| RG-19 | Le rôle d'un Analyste n'est pas modifié tant qu'il a un incident « Assigné » ou « En cours » ; son habilitation n'est pas abaissée sous la classification d'un de ces incidents. Il faut d'abord réassigner ces incidents. |

Les règles critiques sont les **invariants et les gardes** du modèle Event-B :
- **M0** (machine abstraite, cycle de vie) : RG-01, RG-02, RG-03 ;
- **M1** (1er raffinement : rôles, permissions, affectation, séparation des tâches) : RG-06, RG-07, RG-08, RG-19 (rôle) ;
- **M2** (2e et dernier raffinement : habilitations, classification, propriété, demandes de modification) : RG-04, RG-05, RG-09 à RG-13, RG-16 à RG-18, RG-19 (habilitation).

Un **invariant** est prouvé vrai dans tous les états (RG-01, RG-02, RG-03, RG-06, RG-07, RG-08, RG-09, RG-13, RG-17, RG-18). Une **garde** rend l'action impossible si la condition est fausse (RG-04, RG-05, RG-10, RG-11, RG-12, RG-16, RG-19). RG-14 (historique et motif) et RG-15 (justification d'une correction) ne sont pas modélisées : elles sont vérifiées par des tests.

## 5. Exigences non fonctionnelles

### 5.1 Exigences de sécurité
Références : chapitres et sections de l'**OWASP ASVS 5.0.0** (mai 2025) et catégories de l'**OWASP Top 10:2025**. Chaque exigence est vérifiée par au moins un test ; les plus critiques sont aussi démontrées par un scénario d'attaque (§ 6).
| ID | Exigence | OWASP ASVS 5.0 | OWASP Top 10:2025 | Scénario |
|---|---|---|---|---|
| ES-01 | Mots de passe hachés avec Argon2id ; politique de robustesse | V6.2, V11.4 | A07 | S3 |
| ES-02 | MFA TOTP obligatoire pour tous les comptes | V6.5 | A07 | S3 |
| ES-03 | Limitation des tentatives (mot de passe et code MFA), verrouillage temporaire, message générique qui ne révèle pas si le compte existe | V6.3, V2.4 | A07 | S3 |
| ES-04 | Sessions sécurisées : cookies HttpOnly, Secure, SameSite ; expiration ; identifiant de session régénéré après connexion | V7, V3.3 | A07 | — |
| ES-05 | Contrôle d'accès RBAC + ABAC vérifié côté serveur pour chaque requête et chaque objet ; refus par défaut | V8 | A01 | S1 |
| ES-06 | Validation de toutes les entrées côté serveur ; requêtes paramétrées | V2.2, V1.2 | A05 | S2 |
| ES-07 | Encodage des sorties et Content Security Policy stricte | V1.2, V3.4 | A05 | S2 |
| ES-08 | Protection CSRF | V3.5 | A01 | — |
| ES-09 | Chiffrement en transit (TLS 1.2 minimum, 1.3 recommandé) | V12 | A04 | — |
| ES-10 | Chiffrement au repos des champs sensibles (AES-256-GCM) | V11, V14 | A04 | S5 |
| ES-11 | Secrets hors du code source ; aucun secret dans Git | V13.3 | A02 | S6 |
| ES-12 | Journal d'audit en ajout seul, chaîné par hachage SHA-256 ; refus d'accès journalisés | V16.3, V16.4 | A09 | S4 |
| ES-13 | Messages d'erreur sans information technique sensible ; en cas d'erreur, l'accès est refusé | V16.5 | A10 | — |
| ES-14 | En-têtes de sécurité HTTP (HSTS, X-Content-Type-Options, etc.) | V3.4 | A02 | — |
| ES-15 | WAF devant l'application | Défense en profondeur | A05 | S2, S3 |
| ES-16 | Conteneurs non-root, images scannées, réseau segmenté | CIS Docker Benchmark | A02 | S6 |
| ES-17 | Pipeline CI/CD avec SAST, SCA, détection de secrets, DAST, scan d'images, et barrière bloquante — **phase finale** | DevSecOps | A03, A08 | S6 |
| ES-18 | Séparation des tâches entre Administrateur, Auditeur et rôles opérationnels ; le Responsable SOC ne traite pas lui-même les incidents | V8 | A01 | — |
| ES-19 | Sécurité par défaut : aucun compte ni mot de passe par défaut ; le premier administrateur est créé au premier lancement, avec MFA obligatoire | V13 | A02, A07 | S3 |
| ES-20 | Toute demande de modification et toute décision de qualification sont journalisées (qui, quand, valeur avant / après, justification) | V16.3 | A09 | S4 |

### 5.2 Autres exigences
| ID | Exigence |
|---|---|
| ENF-01 | **Performance** : affichage d'une page courante en moins de 2 secondes en environnement de test |
| ENF-02 | **Utilisabilité** : interface en français, écran d'ordinateur d'abord (1280 px minimum), contraste WCAG AA |
| ENF-03 | **Maintenabilité** : architecture en couches, code testé, conventions documentées ; règles de pré-qualification regroupées dans une table facile à modifier |
| ENF-04 | **Portabilité** : lancement complet avec Docker Compose, à partir du README |
| ENF-05 | **Traçabilité** : chaque exigence de sécurité reliée à un test et, si possible, à un invariant Event-B |
| ENF-06 | **Protection des données personnelles** : minimisation des données collectées (loi 09-08) |
| ENF-07 | **Explicabilité** : chaque proposition automatique affiche la règle qui l'a produite |

## 6. Exigences obligatoires du module : Avant / Après / Validation
Deux versions de la plateforme, dans un environnement de test isolé :
- **v0-vulnerable** : contient des failles volontaires et réalistes ;
- **v1-secure** : contient les contre-mesures.

| # | Avant (v0) | Après (v1) | Validation |
|---|---|---|---|
| S1 ★ | IDOR : RBAC seul, lecture d'un incident non autorisé | RBAC + ABAC (ES-05) | Tests d'autorisation, ZAP |
| S2 ★ | XSS stockée dans la description | ES-06, ES-07, ES-15 | Charges XSS rejouées sur v0 et v1 |
| S3 ★ | Force brute sur la connexion | ES-01, ES-02, ES-03 | Hydra en laboratoire, taux de réussite mesuré |
| S4 | Altération du journal d'audit | ES-12 | Altération détectée par la vérification d'intégrité |
| S5 | Vol de la base de données | ES-10 | Données sensibles illisibles |
| S6 | Dépendance vulnérable ou secret commité — **phase finale** | ES-11, ES-17 | Pipeline bloqué |

★ = prioritaire. Les attaques ne sont exécutées que sur notre propre environnement de test.

## 7. Contraintes
| Type | Contrainte |
|---|---|
| Délai | Soutenance fin janvier 2027 ; temps très limité : développement **en local** d'abord |
| Équipe | Binôme ; un seul poste de développement ; revue par le binôme sur GitHub |
| Technique | Backend Spring Boot (Java), frontend Next.js (TypeScript) ; Event-B avec Rodin ; Docker |
| Matériel | PC Windows 10, 16 Go de RAM |
| Budget | 0 € : outils gratuits ou open source |
| Académique | Chaque choix technologique justifié (fiches ADR dans `docs/adr/`) ; état de l'art de 3 outils existants |

## 8. Périmètre
- **Inclus (MVP)** : BF-01 à BF-16, BF-19 à BF-21, BF-23 à BF-28 ; scénarios S1, S2, S3 ; modèle Event-B M0 à M2 ; développement et tests en local.
- **Lot 2** : BF-17, BF-18 ; scénarios S4, S5 complets.
- **Phase finale (seulement si tout le reste est terminé)** : pipeline DevSecOps (ES-17, scénario S6), puis connexion à Wazuh (BF-22).
- **Exclu** : application mobile, interface multilingue, intelligence artificielle, haute disponibilité, automatisation de type SOAR.

## 9. Livrables
| Phase | Livrable |
|---|---|
| 1 | Ce cahier des charges ; état de l'art (`docs/ETAT-DE-L-ART.md`) |
| 2 | Diagrammes UML, modèle de menaces STRIDE, modèle Event-B prouvé, maquettes |
| 3 | Dossier d'architecture, fiches ADR |
| 4 | Code source v0 et v1 (pipeline CI/CD en phase finale) |
| 5 | Rapport de tests et de validation, avec résultats chiffrés |
| 6 | Rapport final (LaTeX), présentation, démonstration, vidéo de secours |

## 10. Critères d'acceptation globaux
- [ ] Tous les besoins de priorité M sont réalisés et testés.
- [ ] Toutes les règles de gestion sont respectées par l'API (tests) ; les règles critiques sont prouvées en Event-B (§ 4.6).
- [ ] Les 3 scénarios prioritaires (S1, S2, S3) sont démontrés Avant / Après / Validation.
- [ ] Chaque règle de pré-qualification (G1–G7, C1–C4) est couverte par un test.
- [ ] Chaque règle de gestion (RG-01 à RG-19) est couverte par un test qui l'accepte et un test qui la refuse.
- [ ] L'application se lance en suivant le README.
- [ ] Chaque choix technologique a sa fiche ADR.
- [ ] Phase finale (si réalisée) : le pipeline bloque une vulnérabilité critique.
