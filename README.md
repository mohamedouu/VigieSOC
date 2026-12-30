# VigieSOC

Plateforme web sécurisée de gestion des incidents de cybersécurité : déclarer, qualifier, affecter, traiter, clôturer.
Projet M18, Master 2I2S (Université Mohammed V, Rabat).

**État actuel** : le backend (API) est complet. L'interface web n'est pas encore livrée.

## Prérequis

| Outil | Version | Utilisé pour |
|---|---|---|
| Docker Desktop | 29 ou plus, avec Compose v2 | lancer l'application, lancer les tests |
| PowerShell | 5.1 (fourni avec Windows) | créer le fichier `.env` |
| JDK | 25 | lancer les tests (inutile pour lancer l'application) |

Maven n'est pas à installer : le projet contient le Maven Wrapper (`mvnw`).

## Installation

Dans le dossier du projet, créez le fichier `.env` avec des secrets aléatoires :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\initialiser-env.ps1
```

Le script n'affiche aucun secret et ne remplace jamais un `.env` existant. Ce fichier ne doit jamais être publié.
Gardez-en une copie sûre : sans `VIGIESOC_CLE_CHIFFREMENT`, les champs chiffrés de la base ne sont plus lisibles.

## Lancement

```powershell
docker compose -f compose.yaml -f compose.dev.yaml up --build -d --wait
```

La première construction dure quelques minutes. Vérifiez ensuite que l'application répond :

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

La réponse attendue est `status : UP`. L'API écoute seulement sur ce PC (`127.0.0.1:8080`) ; la base de données n'est pas
accessible depuis l'extérieur de Docker.

Arrêt, en gardant les données :

```powershell
docker compose -f compose.yaml -f compose.dev.yaml down
```

### Premier compte

Aucun compte n'est livré avec l'application. Au premier démarrage, un administrateur est créé avec les valeurs de `.env` :
`VIGIESOC_ADMIN_IDENTIFIANT` et `VIGIESOC_ADMIN_MOT_DE_PASSE_INITIAL`. À la première connexion, il doit choisir un nouveau
mot de passe, puis activer la double authentification.

## Données de démonstration

Le profil `demo` ajoute 10 comptes et 15 incidents fictifs. Il n'est jamais actif par défaut, et il se charge seulement dans
une base neuve (qui ne contient que le premier administrateur).

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev,demo'
docker compose -f compose.yaml -f compose.dev.yaml up --build -d --wait
```

Tous ces comptes ont le même mot de passe : la valeur de `VIGIESOC_DEMO_MOT_DE_PASSE` dans `.env`. La double authentification
s'active à la première connexion de chacun.

| Identifiant | Rôle | Habilitation | À montrer |
|---|---|---|---|
| `f.elidrissi` | Déclarant | Interne | ses 3 incidents, en vue limitée ; une demande de modification en attente |
| `r.lahlou` | Déclarant | Interne | ne voit pas les incidents des autres déclarants |
| `y.benali` | Analyste SOC | Confidentiel | qualifier `INC-…-0148` ; répondre à la demande sur `INC-…-0147` |
| `s.tazi` | Analyste SOC | Confidentiel | ne voit pas les incidents Secret |
| `o.elfassi` | Analyste SOC | Interne | deux lectures refusées dans le journal d'audit |
| `n.berrada` | Analyste SOC | Secret | traite les incidents Secret |
| `k.alaoui` | Responsable SOC | Secret | assigner, rejeter, clôturer |
| `h.ouazzani` | Administrateur | aucune | gérer les comptes ; aucun accès aux incidents |
| `l.chraibi` | Auditeur | aucune | lire et vérifier le journal d'audit |
| `i.sefrioui` | Déclarant | Interne | compte désactivé : connexion refusée |

## API

Le contrat est dans `docs/api/openapi.json`. Avec le profil `dev`, il est aussi servi sur `/v3/api-docs`, à une personne
connectée. La session utilise un cookie ; chaque requête `POST` ou `PATCH` renvoie la valeur du cookie `XSRF-TOKEN` dans
l'en-tête `X-XSRF-TOKEN`.

## Tests

Docker Desktop doit être démarré : les tests utilisent une vraie base PostgreSQL, créée puis supprimée automatiquement.

```powershell
cd backend
.\mvnw.cmd verify
```

Durée : 1 à 2 minutes. Aucun fichier `.env` n'est nécessaire.

## Dépannage

| Message ou problème | Solution |
|---|---|
| `variable absente` au lancement de Docker Compose | Le fichier `.env` manque : relancez `scripts\initialiser-env.ps1`. |
| Le port 8080 est déjà utilisé | Arrêtez l'autre programme, ou changez `127.0.0.1:8080:8080` dans `compose.dev.yaml`. |
| `password authentication failed` dans les journaux | La base a été créée avec un autre `.env`. Remettez l'ancien fichier, ou recréez la base (ci-dessous). |
| `Migration checksum mismatch` dans les journaux | La base vient d'une ancienne version de développement. Recréez-la (ci-dessous). |
| `Données de démonstration non chargées` | La base contient déjà d'autres comptes. Recréez-la pour charger la démonstration. |
| Le backend redémarre sans cesse | `docker compose logs backend` : le message explique quelle variable corriger. |
| Les tests échouent avec `Could not find a valid Docker environment` | Démarrez Docker Desktop. |

Recréer une base vide. **Attention : cette commande supprime définitivement toutes les données de l'application.**

```powershell
docker compose -f compose.yaml -f compose.dev.yaml down -v
```

## Organisation du dépôt

| Dossier | Contenu |
|---|---|
| `backend/` | API Spring Boot (Java 25), migrations PostgreSQL et tests |
| `docs/` | cahier des charges, architecture, choix techniques (`docs/adr/`), diagrammes, contrat d'API |
| `securite/` | contrôle d'accès RBAC + ABAC, modèle de menaces STRIDE |
| `eventb/` | modèles formels Event-B |
| `design/maquettes/` | maquettes des écrans |
| `scripts/` | création du fichier `.env` |

Documents principaux : [cahier des charges](docs/CAHIER-DES-CHARGES.md), [vision](docs/VISION.md),
[compréhension du sujet](docs/COMPREHENSION.md), [architecture](docs/ARCHITECTURE.md),
[contrôle d'accès](securite/CONTROLE-ACCES.md).
