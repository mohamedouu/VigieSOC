# CAHIER DES CHARGES — VigieSOC

> Phase 1. Version 1.1 — 29 novembre 2026 (correction des règles RG-04 et RG-05). À relire par le binôme, puis à valider.
> Projet M18 « Projet de Développement de Systèmes Sécurisés », Master 2I2S, Université Mohammed V de Rabat.

## 1. Contexte et problématique
Dans beaucoup d'organisations, les incidents de cybersécurité (compte compromis, poste infecté, hameçonnage, fuite de données) sont suivis par e-mail ou dans des tableurs. Il n'y a alors ni confidentialité, ni traçabilité, ni processus garanti.

Or les informations d'un incident sont très sensibles : un attaquant qui y accède sait ce que l'organisation a détecté et ce qu'elle n'a pas vu.

**Problématique :** comment concevoir et développer une plateforme de gestion des incidents qui garantit la confidentialité des informations, la traçabilité des opérations et la conformité du cycle de vie, et dont la sécurité est **démontrée** par des tests et par une spécification formelle ?

Détail des motivations : `docs/COMPREHENSION.md`.

## 2. Objectifs
| # | Objectif | Mesure de réussite |
|---|---|---|
| O1 | Gérer le cycle de vie complet d'un incident | Toutes les transitions autorisées fonctionnent ; les transitions interdites sont refusées |
| O2 | Protéger l'accès aux incidents | Modèle RBAC + ABAC appliqué côté serveur et couvert par des tests |
| O3 | Tracer chaque action | Journal d'audit infalsifiable ; toute altération est détectée |
| O4 | Prouver la conformité du cycle de vie | Modèle Event-B : 100 % des obligations de preuve déchargées sous Rodin |
| O5 | Démontrer l'efficacité des contre-mesures | Chaque attaque réussit sur v0 et échoue sur v1 |
| O6 | Intégrer la sécurité dès le début (DevSecOps) | Le pipeline bloque une vulnérabilité critique |

## 3. Acteurs
| Acteur | Description | Habilitation typique |
|---|---|---|
| **Déclarant** | Employé qui signale un incident et suit les siens | Interne |
| **Analyste SOC (N1)** | Qualifie et traite les incidents qui lui sont assignés | Confidentiel |
| **Responsable SOC** | Assigne, rejette, clôture ; supervise les délais | Secret |
| **Administrateur** | Gère les comptes, les rôles et les habilitations ; ne lit aucun incident | — |
| **Auditeur** | Consulte le journal d'audit et vérifie son intégrité ; ne modifie rien | — |
| **Wazuh** (système externe, extension) | Envoie une alerte qui crée automatiquement un incident | — |

## 4. Besoins fonctionnels
Priorité : **M** = indispensable (MVP), **S** = souhaitable (lot 2), **E** = extension.

### 4.1 Authentification et comptes
| ID | Besoin | Priorité |
|---|---|---|
| BF-01 | Se connecter avec un identifiant et un mot de passe | M |
| BF-02 | Valider un second facteur TOTP (MFA) à chaque connexion | M |
| BF-03 | Enrôler la MFA au premier accès (QR code) | M |
| BF-04 | Se déconnecter ; la session expire après une période d'inactivité | M |
| BF-05 | L'Administrateur crée, modifie, désactive un compte et attribue rôle et habilitation | M |

### 4.2 Gestion des incidents
| ID | Besoin | Priorité |
|---|---|---|
| BF-06 | Déclarer un incident : titre, description, catégorie, éléments techniques | M |
| BF-07 | Lister les incidents avec filtres (statut, gravité, classification) et recherche | M |
| BF-08 | Consulter le détail d'un incident : informations, chronologie, commentaires | M |
| BF-09 | Qualifier un incident : gravité, classification, technique MITRE ATT&CK | M |
| BF-10 | Assigner un incident à un analyste ; le réassigner | M |
| BF-11 | Rejeter un incident (faux positif) avec un motif | M |
| BF-12 | Passer un incident « En cours », puis le marquer « Résolu » avec un compte rendu | M |
| BF-13 | Escalader un incident au Responsable SOC | M |
| BF-14 | Clôturer un incident résolu | M |
| BF-15 | Ajouter un commentaire à un incident | M |
| BF-16 | Enregistrer automatiquement chaque action dans la chronologie de l'incident | M |
| BF-17 | Joindre des pièces (journaux, captures) à un incident | S |
| BF-18 | Exporter le rapport d'un incident en PDF | S |

### 4.3 Supervision et audit
| ID | Besoin | Priorité |
|---|---|---|
| BF-19 | Tableau de bord adapté au rôle : incidents par statut et gravité, délais de traitement | M |
| BF-20 | Consulter le journal d'audit (qui, quoi, quand, résultat) | M |
| BF-21 | Lancer la vérification d'intégrité du journal d'audit et voir le résultat | M |
| BF-22 | Créer automatiquement un incident à partir d'une alerte Wazuh, avec sa technique MITRE ATT&CK | E |

### 4.4 Règles de gestion
| ID | Règle |
|---|---|
| RG-01 | Cycle de vie : Nouveau → Qualifié → Assigné → En cours → Résolu → Clôturé ; Qualifié → Rejeté. Aucune autre transition. |
| RG-02 | Un incident « Assigné » ou « En cours » a toujours exactement un analyste responsable. |
| RG-03 | Un incident « Clôturé » ou « Rejeté » n'est plus modifiable. |
| RG-04 | Un utilisateur n'accède à un incident que si son habilitation ≥ la classification de l'incident (seule exception : RG-05). |
| RG-05 | Un Déclarant n'accède qu'aux incidents qu'il a déclarés. Pour ses propres incidents, il peut toujours consulter le statut et les informations qu'il a lui-même fournies, quelle que soit la classification ; les éléments ajoutés par le SOC (qualification, indicateurs, analyse, commentaires des analystes) restent soumis à RG-04. |
| RG-06 | Un Analyste ne modifie que les incidents qui lui sont assignés. |
| RG-07 | Un Responsable ne clôture pas un incident qu'il a lui-même déclaré. |
| RG-08 | Un Administrateur ne modifie ni son propre rôle ni sa propre habilitation. |
| RG-09 | Un incident non encore qualifié est traité comme « Confidentiel » par défaut. |

Ces règles sont les **invariants et les gardes** du modèle Event-B (M0 : RG-01 à RG-03 ; M1 : rôles ; M2 : RG-04 à RG-06).

## 5. Exigences non fonctionnelles

### 5.1 Exigences de sécurité
| ID | Exigence | Référence | Scénario |
|---|---|---|---|
| ES-01 | Mots de passe hachés avec Argon2id ; politique de robustesse | OWASP ASVS V2 | S3 |
| ES-02 | MFA TOTP obligatoire pour tous les comptes | ASVS V2 | S3 |
| ES-03 | Limitation du nombre de tentatives de connexion et verrouillage temporaire | ASVS V2 | S3 |
| ES-04 | Sessions sécurisées : cookies HttpOnly, Secure, SameSite ; expiration | ASVS V3 | — |
| ES-05 | Contrôle d'accès RBAC + ABAC vérifié côté serveur pour chaque requête et chaque objet ; refus par défaut | ASVS V4, OWASP A01 | S1 |
| ES-06 | Validation de toutes les entrées côté serveur ; requêtes paramétrées | ASVS V5, OWASP A03 | S2 |
| ES-07 | Encodage des sorties et Content Security Policy stricte | ASVS V5, V14 | S2 |
| ES-08 | Protection CSRF | ASVS V4 | — |
| ES-09 | Chiffrement en transit (TLS 1.2 minimum, 1.3 recommandé) | ASVS V9 | — |
| ES-10 | Chiffrement au repos des champs sensibles (AES-256-GCM) | ASVS V6 | S5 |
| ES-11 | Secrets hors du code source ; aucun secret dans Git | ASVS V6 | S6 |
| ES-12 | Journal d'audit en ajout seul, chaîné par hachage SHA-256 ; refus d'accès journalisés | ASVS V7 | S4 |
| ES-13 | Messages d'erreur sans information technique sensible | ASVS V7 | — |
| ES-14 | En-têtes de sécurité HTTP (HSTS, X-Content-Type-Options, etc.) | ASVS V14 | — |
| ES-15 | WAF devant l'application | Défense en profondeur | S2, S3 |
| ES-16 | Conteneurs non-root, images scannées, réseau segmenté | CIS Docker | S6 |
| ES-17 | Pipeline CI/CD avec SAST, SCA, détection de secrets, DAST, scan d'images, et barrière bloquante | DevSecOps | S6 |
| ES-18 | Séparation des tâches entre Administrateur, Auditeur et rôles opérationnels | Moindre privilège | — |

### 5.2 Autres exigences
| ID | Exigence |
|---|---|
| ENF-01 | **Performance** : affichage d'une page courante en moins de 2 secondes en environnement de test |
| ENF-02 | **Utilisabilité** : interface en français, écran d'ordinateur d'abord (1280 px minimum), contraste WCAG AA |
| ENF-03 | **Maintenabilité** : architecture en couches, code testé, conventions documentées |
| ENF-04 | **Portabilité** : lancement complet avec Docker Compose, à partir du README |
| ENF-05 | **Traçabilité** : chaque exigence de sécurité reliée à un test et, si possible, à un invariant Event-B |
| ENF-06 | **Protection des données personnelles** : minimisation des données collectées (loi 09-08) |

## 6. Exigences obligatoires du module : Avant / Après / Validation
Deux versions de la plateforme, dans un environnement de test isolé :
- **v0-vulnerable** : contient des failles volontaires et réalistes ;
- **v1-secure** : contient les contre-mesures.

| # | Avant (v0) | Après (v1) | Validation |
|---|---|---|---|
| S1 ★ | IDOR : RBAC seul, lecture d'un incident non autorisé | RBAC + ABAC (ES-05) | Tests d'autorisation, OWASP ZAP |
| S2 ★ | XSS stockée dans la description | ES-06, ES-07, ES-15 | Charges XSS rejouées sur v0 et v1 |
| S3 ★ | Force brute sur la connexion | ES-01, ES-02, ES-03 | Hydra en laboratoire, taux de réussite mesuré |
| S4 | Altération du journal d'audit | ES-12 | Altération détectée par la vérification d'intégrité |
| S5 | Vol de la base de données | ES-10 | Données sensibles illisibles |
| S6 ★ | Dépendance vulnérable ou secret commité | ES-11, ES-17 | Pipeline bloqué |

★ = prioritaire. Les attaques ne sont exécutées que sur notre propre environnement de test.

## 7. Contraintes
| Type | Contrainte |
|---|---|
| Délai | Soutenance fin janvier 2027 |
| Équipe | Binôme ; un seul poste de développement ; revue par le binôme sur GitHub |
| Technique | Backend Spring Boot (Java), frontend Next.js (TypeScript) ; Event-B avec Rodin ; Docker |
| Matériel | PC Windows 10, 16 Go de RAM |
| Budget | 0 € : outils gratuits ou open source |
| Académique | Chaque choix technologique justifié (fiches ADR dans `docs/adr/`) |

## 8. Périmètre
- **Inclus (MVP)** : BF-01 à BF-16, BF-19 à BF-21 ; scénarios S1, S2, S3, S6 ; modèle Event-B M0 à M2 ; pipeline DevSecOps.
- **Lot 2** : BF-17, BF-18 ; scénarios S4, S5 complets.
- **Extension** : BF-22 (Wazuh).
- **Exclu** : application mobile, interface multilingue, intelligence artificielle, haute disponibilité.

## 9. Livrables
| Phase | Livrable |
|---|---|
| 1 | Ce cahier des charges |
| 2 | Diagrammes UML, modèle de menaces STRIDE, modèle Event-B prouvé, maquettes |
| 3 | Dossier d'architecture, fiches ADR |
| 4 | Code source v0 et v1, pipeline CI/CD |
| 5 | Rapport de tests et de validation, avec résultats chiffrés |
| 6 | Rapport final (LaTeX), présentation, démonstration, vidéo de secours |

## 10. Critères d'acceptation globaux
- [ ] Tous les besoins de priorité M sont réalisés et testés.
- [ ] Toutes les règles de gestion sont respectées par l'API (tests) et prouvées en Event-B.
- [ ] Les 4 scénarios prioritaires sont démontrés Avant / Après / Validation.
- [ ] Le pipeline bloque une vulnérabilité critique.
- [ ] L'application se lance en suivant le README.
- [ ] Chaque choix technologique a sa fiche ADR.
