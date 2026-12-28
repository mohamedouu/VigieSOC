# ADR-001 — Spring Boot pour le backend

- **Date** : 28 décembre 2026
- **Statut** : Accepté

## Contexte
Le backend porte **toute la sécurité** de VigieSOC : authentification avec MFA, contrôle d'accès RBAC + ABAC, validation des entrées, journal d'audit. Le besoin qui départage les outils est le suivant : vérifier, **avant chaque action**, le rôle de l'utilisateur **et** les attributs de l'incident précis (règles A1 à A8 de `securite/CONTROLE-ACCES.md`). C'est la contre-mesure du scénario S1 (IDOR).

Contraintes : délai court, budget nul, exécution locale dans Docker, règles à relier au modèle Event-B et aux tests.

## Options envisagées
| Critère (poids) | Spring Boot (Java) | ASP.NET Core (C#) | Django (Python) | Express (Node.js) |
|---|:-:|:-:|:-:|:-:|
| Sécurité (30 %) | 5 | 5 | 4 | 3 |
| Maturité et écosystème (20 %) | 5 | 5 | 5 | 5 |
| Facilité de test et de preuve (20 %) | 5 | 5 | 4 | 4 |
| Adéquation au projet (20 %) | 5 | 4 | 4 | 3 |
| Coût et effort (10 %) | 3 | 3 | 4 | 4 |
| **Score pondéré** | **4,8** | **4,6** | **4,2** | **3,7** |

Notes de 1 à 5, estimées par l'équipe à partir des documentations officielles.

## Décision
Nous choisissons **Spring Boot 4.2.1 avec Java 25 (LTS)**.
- Spring Boot 4.2 : support gratuit jusqu'au 31 décembre 2027 ; compatible avec Java 17 à 27.
- La branche 4.0 est écartée : son support gratuit s'arrête le 31 décembre 2026.
- La dernière version corrective sera reprise au début du développement.

## Justification (pourquoi celle-ci et pas les autres)
- **Pourquoi Spring Boot :** RBAC et ABAC s'écrivent sur **une seule ligne**, au-dessus de la méthode protégée. La règle est visible, centralisée et testable :
  ```java
  @PreAuthorize("hasAuthority('INCIDENT_RESOLVE') and @incidentAccessPolicy.canResolve(authentication, #incidentId)")
  ```
  Si la décision est négative, la méthode n'est jamais exécutée. Spring Security fournit aussi le hachage Argon2id, la protection CSRF, la gestion des sessions et les en-têtes HTTP. Le typage fort de Java permet de représenter les 7 statuts par une énumération, comme l'ensemble STATUTS du modèle Event-B.
- **Pourquoi pas ASP.NET Core :** c'est l'alternative la plus proche, d'un niveau de sécurité équivalent. Mais son attribut `[Authorize]` est évalué **avant** le chargement de la ressource. Pour une décision par objet, sa documentation demande d'appeler le service d'autorisation dans le code de chaque méthode. Un appel oublié crée une faille IDOR, exactement notre scénario S1.
- **Pourquoi pas Django :** très complet, mais sa documentation classe les permissions par objet parmi les fonctions à ajouter avec un paquet externe. La limitation des tentatives de connexion n'est pas fournie non plus.
- **Pourquoi pas Express :** volontairement minimal. Authentification, sessions, CSRF, validation et autorisation viennent de bibliothèques séparées, à choisir, assembler et suivre une par une.

## Conséquences
- **Avantages obtenus :** règles A1 à A8 dans une seule classe ; un test JUnit par règle ; lien direct entre garde Event-B, code et test.
- **Limites acceptées :** consommation mémoire et temps de démarrage plus élevés qu'avec Node.js ; beaucoup de configuration automatique à comprendre.
- **Ce qu'il faudra surveiller :**
  - `@PreAuthorize` n'est pas actif par défaut : il faut `@EnableMethodSecurity`. Un test doit prouver qu'un accès interdit est bien refusé.
  - Une méthode protégée appelée depuis la même classe contourne le contrôle (mécanisme de proxy).
  - Le code TOTP n'est pas fourni par Spring Security : bibliothèque ou implémentation de la RFC 6238 à choisir.
  - Suivre les versions correctives de sécurité.

## Sources
- Spring Security, *Method Security* : https://docs.spring.io/spring-security/reference/servlet/authorization/method-security.html
- Spring Boot, versions et fin de support : https://endoflife.date/spring-boot
- Microsoft, *Resource-based authorization in ASP.NET Core* : https://learn.microsoft.com/aspnet/core/security/authorization/resourcebased
- Django, *User authentication* : https://docs.djangoproject.com/en/stable/topics/auth/
