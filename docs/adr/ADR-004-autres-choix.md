# ADR-004 — Autres choix techniques (fiches courtes)

- **Date** : 30 décembre 2026
- **Statut** : Accepté

Les trois choix qui structurent le projet ont leur fiche complète : Spring Boot (ADR-001), Next.js (ADR-002), PostgreSQL (ADR-003). Les autres choix sont regroupés ici, chacun avec la même logique : le besoin, le choix, pourquoi pas les autres, la limite acceptée.

**Règle suivie :** entre deux solutions qui respectent le cahier des charges, nous prenons la plus simple.

## 1. Spring Security (authentification et autorisation)
- **Besoin :** sessions, MFA, RBAC et ABAC sur chaque action (ES-02 à ES-05, ES-08).
- **Pourquoi pas Keycloak :** très complet, mais c'est un serveur de plus à installer, sécuriser et sauvegarder. Il est utile pour plusieurs applications ; nous en avons une seule. Nos règles par objet resteraient de toute façon dans notre code.
- **Pourquoi pas Apache Shiro :** plus simple, mais moins intégré à Spring Boot (CSRF, en-têtes, tests).
- **Pourquoi pas des filtres écrits à la main :** écrire soi-même la gestion des sessions est une source classique de failles.
- **Limite acceptée :** configuration riche, à vérifier par des tests.

## 2. RBAC + ABAC (modèle de contrôle d'accès)
- **Besoin :** « un analyste peut résoudre » **et** « seulement l'incident qui lui est assigné ».
- **Pourquoi pas RBAC seul :** il laisse passer l'IDOR (scénario S1).
- **Pourquoi pas ABAC seul :** toutes les règles deviennent des conditions, difficiles à lire et à auditer.
- **Pourquoi pas des listes d'accès (ACL) :** il faudrait enregistrer et mettre à jour les droits de chaque utilisateur sur chaque incident.
- **Limite acceptée :** deux couches à tester. Détail : `securite/CONTROLE-ACCES.md`.

## 3. Point de décision écrit en Java (PDP)
- **Besoin :** évaluer 8 règles (A1 à A8) au même endroit.
- **Pourquoi pas Open Policy Agent (OPA) :** un service et un langage (Rego) en plus. Il est intéressant quand plusieurs applications partagent les mêmes règles.
- **Pourquoi pas Casbin :** modèle générique ; nos règles sur le statut et la séparation des tâches demanderaient quand même du code.
- **Limite acceptée :** changer une règle demande de livrer une nouvelle version. C'est acceptable : les règles sont aussi prouvées dans le modèle formel.

## 4. Event-B avec Rodin (spécification formelle)
- **Besoin :** prouver des règles sur un système où des événements arrivent (déclarer, assigner, clôturer).
- **Pourquoi pas la méthode B classique (Atelier B) :** elle vise la construction d'un programme prouvé jusqu'au code. Notre code est en Java : la génération de code ne nous sert pas.
- **Pourquoi pas TLA+ :** très bon pour les systèmes distribués ; son usage courant repose sur l'exploration d'états (model checking), sur un nombre limité d'objets. Rodin crée les obligations de preuve et prouve pour un nombre quelconque d'incidents.
- **Pourquoi pas Alloy :** il cherche des contre-exemples sur une petite taille ; ce n'est pas une preuve générale.
- **Limite acceptée :** c'est le **modèle** qui est prouvé, pas le code. Le lien avec le code est fait par les tests.

## 5. Algorithmes cryptographiques
| Usage | Choix | Pourquoi pas les autres |
|---|---|---|
| Mots de passe (ES-01) | **Argon2id**, au minimum 19 Mio, 2 itérations, parallélisme 1 (recommandation OWASP) | bcrypt utilise peu de mémoire et se limite à 72 octets ; PBKDF2 n'utilise que le processeur : tous deux résistent moins aux cartes graphiques |
| Champs sensibles (ES-10) | **AES-256-GCM** | AES-CBC chiffre mais ne détecte pas une modification ; GCM chiffre **et** authentifie |
| Journal d'audit (ES-12) | **SHA-256** chaîné | SHA-1 et MD5 sont cassés (collisions) |
| Second facteur (ES-02) | **TOTP** (RFC 6238) | Le SMS dépend du réseau téléphonique (interception, échange de carte SIM) et coûte de l'argent ; une clé FIDO2 est plus sûre, mais demande du matériel |

- **Limites acceptées :** le TOTP ne résiste pas à l'hameçonnage en temps réel. En GCM, un vecteur d'initialisation ne doit **jamais** être réutilisé avec la même clé : il sera tiré au hasard à chaque chiffrement.

## 6. Docker et Docker Compose
- **Besoin :** lancer toute la plateforme avec une commande, avec des réseaux séparés (ES-16, ENF-04).
- **Pourquoi pas des machines virtuelles :** trop lourdes pour un PC de 16 Go.
- **Pourquoi pas Kubernetes :** fait pour plusieurs serveurs et la haute disponibilité, qui est hors périmètre.
- **Limite acceptée :** les conteneurs partagent le noyau du système : isolation moins forte qu'une machine virtuelle.

## 7. Nginx + ModSecurity + OWASP CRS (pare-feu applicatif, WAF)
- **Besoin :** une protection en plus devant l'application (ES-15).
- **Choix :** image officielle du projet OWASP CRS, branche à support long (LTS), version exacte fixée à l'initialisation.
- **Pourquoi pas de WAF :** on perd une couche de défense et une démonstration utile pour S2 et S3.
- **Pourquoi pas un WAF dans le cloud :** payant, et inutile pour une application locale.
- **Limite acceptée :** un WAF peut bloquer une requête normale (faux positif) et ne corrige aucune faille. Les tests Avant / Après de S2 seront donc faits **sans** et **avec** le WAF, pour montrer que l'application se défend seule.

## 8. GitHub Actions (intégration continue) — phase finale
- **Pourquoi pas GitLab CI :** équivalent, mais le code est déjà sur GitHub.
- **Pourquoi pas Jenkins :** un serveur à installer et à maintenir.
- **Limite acceptée :** dépendance à des actions écrites par d'autres : voir le point 9.

## 9. Outils de sécurité du pipeline — phase finale
| Contrôle | Outil | Ce qu'il cherche |
|---|---|---|
| Secrets | Gitleaks | Mots de passe et clés dans Git |
| Code (SAST) | Semgrep | Motifs dangereux dans le code ; plus léger que SonarQube, qui demande un serveur et une base |
| Dépendances (SCA) | OWASP Dependency-Check | Bibliothèques avec une faille connue |
| Images | Trivy | Failles dans les images Docker |
| Application lancée (DAST) | ZAP | Failles visibles de l'extérieur |

- **À surveiller :** en mars 2026, l'action GitHub de Trivy a elle-même été piratée (CVE-2026-33634) : des étiquettes de version pointaient vers du code malveillant. Chaque action sera donc fixée par son **empreinte de commit** complète, jamais par une simple étiquette.

## 10. Wazuh (supervision) — phase finale
- **Besoin :** transformer une alerte en incident (BF-22).
- **Pourquoi pas Splunk :** produit commercial, version gratuite limitée.
- **Pourquoi pas Elastic :** très bon moteur, mais plus de règles de détection à construire soi-même ; une partie des fonctions est payante.
- **Limite acceptée :** au moins 8 Go de mémoire, la moitié du PC. Il est donc lancé seulement pour la démonstration finale.

## 11. STRIDE (modèle de menaces)
- **Besoin :** trouver les menaces de façon organisée, en peu de temps.
- **Pourquoi pas PASTA :** sept étapes, centrées sur le risque métier : trop long pour ce projet.
- **Pourquoi pas LINDDUN :** centré sur la vie privée, pas sur la sécurité générale.
- **Limite acceptée :** les notes de risque restent une estimation. Détail : `securite/STRIDE.md`.

## 12. Graphviz et Mermaid (diagrammes UML)
- **Besoin :** des diagrammes écrits en texte, donc suivis dans Git comme du code.
- **Pourquoi pas StarUML ou draw.io :** fichiers difficiles à comparer d'une version à l'autre.
- **Pourquoi pas PlantUML :** équivalent ; Graphviz permet de placer chaque élément à la main pour éviter les lignes qui se croisent.
- **Limite acceptée :** pas de vérification automatique des règles UML.

## Sources
- OWASP, *Password Storage Cheat Sheet* : https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html
- OWASP CRS, images Docker officielles : https://github.com/coreruleset/modsecurity-crs-docker
- Snyk, compromission de Trivy (mars 2026) : https://snyk.io/articles/trivy-github-actions-supply-chain-compromise/
- Wazuh, déploiement Docker : https://documentation.wazuh.com/current/docker/index.html
- NIST SP 800-63B-4 : https://pages.nist.gov/800-63-4/sp800-63b.html
