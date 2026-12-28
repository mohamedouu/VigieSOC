# Modèle de contrôle d'accès de VigieSOC : RBAC + ABAC

> Version 2 — 12 décembre 2026 (aligné sur le cahier des charges v1.3 : demandes de modification, qualification, classement « Secret », affectation selon l'habilitation). Version 1 — 14 novembre 2026.
> Document de référence pour le code, le modèle Event-B, les tests et la soutenance.

## 1. Pourquoi deux modèles ?

| Modèle | Question à laquelle il répond | Exemple dans VigieSOC |
|---|---|---|
| **RBAC** (Role-Based Access Control, contrôle d'accès basé sur les rôles) | **Quel type d'action** cet utilisateur a-t-il le droit de faire ? | Un Analyste peut « résoudre un incident », un Déclarant ne le peut pas. |
| **ABAC** (Attribute-Based Access Control, contrôle d'accès basé sur les attributs) | A-t-il le droit de faire cette action **sur cet objet précis, maintenant** ? | Cet Analyste peut résoudre **l'incident 147**, car il lui est assigné, son habilitation est suffisante et l'incident est « En cours ». |

**RBAC seul ne suffit pas.** Il dit « les analystes lisent les incidents », mais pas « lesquels ». C'est exactement la faille **IDOR** (scénario S1) : l'utilisateur a le bon rôle, mais lit un objet qui ne le concerne pas.

**ABAC seul serait trop complexe.** Décrire chaque droit uniquement par des attributs rend les règles difficiles à lire, à tester et à auditer.

👉 **VigieSOC utilise un modèle hybride** : RBAC donne les **permissions générales**, ABAC les **restreint objet par objet**.

**Analogie :** dans un bâtiment officiel, le badge « agent » (RBAC) ouvre la porte des bureaux. Mais l'accès à la salle des archives classées dépend aussi de votre niveau d'habilitation, du dossier demandé et de l'heure (ABAC).

---

## 2. Couche 1 — RBAC : les rôles et leurs permissions

| Permission | Déclarant | Analyste N1 | Responsable SOC | Administrateur | Auditeur |
|---|:-:|:-:|:-:|:-:|:-:|
| `INCIDENT_CREATE` (déclarer) | ✅ | ✅ | ✅ | | |
| `INCIDENT_READ` (consulter) | ✅ | ✅ | ✅ | | |
| `COMMENT_CREATE` (commenter) | ✅ | ✅ | ✅ | | |
| `MODIFICATION_REQUEST` (demander une modification de son incident) | ✅ | ✅ | ✅ | | |
| `INCIDENT_QUALIFY` (valider ou corriger la proposition) | | ✅ | ✅ | | |
| `MODIFICATION_DECIDE` (accepter ou refuser une demande) | | ✅ | ✅ | | |
| `INCIDENT_START` (passer en cours) | | ✅ | | | |
| `INCIDENT_RESOLVE` (résoudre) | | ✅ | | | |
| `INCIDENT_ESCALATE` (escalader) | | ✅ | | | |
| `INCIDENT_ASSIGN` (assigner, réassigner) | | | ✅ | | |
| `INCIDENT_REJECT` (rejeter, faux positif) | | | ✅ | | |
| `INCIDENT_CLOSE` (clôturer) | | | ✅ | | |
| `INCIDENT_CLASSIFY_SECRET` (classer « Secret », RG-16) | | | ✅ | | |
| `USER_MANAGE` (comptes, rôles, habilitations) | | | | ✅ | |
| `AUDIT_READ` / `AUDIT_VERIFY` (journal d'audit) | | | | | ✅ |

Principes appliqués :
- **Moindre privilège** (Least Privilege) : chaque rôle n'a que les permissions nécessaires.
- **Séparation des tâches** (Separation of Duties) : l'Administrateur gère les comptes mais **ne lit aucun incident** ; l'Auditeur lit le journal mais **ne modifie rien** ; le Responsable SOC assigne, contrôle et clôture, mais **ne traite pas lui-même** un incident (pas de « passer en cours » ni de « résoudre ») : il ne valide donc jamais son propre travail. Un incident « Secret » est confié à un Analyste à qui l'Administrateur a donné l'habilitation Secret.
- Le code vérifie des **permissions**, jamais des noms de rôles : on peut modifier un rôle sans toucher au code.

---

## 3. Couche 2 — ABAC : les attributs et les règles

### 3.1 Les attributs utilisés
| Catégorie | Attributs |
|---|---|
| **Sujet** (l'utilisateur) | identifiant, rôle, habilitation (Public < Interne < Confidentiel < Secret) |
| **Ressource** (l'incident) | classification, statut, déclarant, analyste assigné, demande de modification en attente |
| **Action** | la permission demandée (ex. `INCIDENT_RESOLVE`) |
| **Environnement** (le contexte) | MFA validée dans la session, compte actif |

### 3.2 Les règles
| # | Règle | Effet | RG |
|---|---|---|---|
| **A1** | **No Read Up** : habilitation(utilisateur) ≥ classification(incident) | Aucune action, même la lecture, sur un incident trop classifié (seule exception : A2) | RG-04, RG-09 |
| **A2** | **Propriété** : un Déclarant n'accède qu'aux incidents **qu'il a déclarés** ; il y voit toujours le statut et ce qu'il a lui-même fourni, quelle que soit la classification ; les éléments ajoutés par le SOC restent soumis à A1. Il ne demande une modification que pour **ses** incidents et **ses** informations | Bloque l'IDOR entre employés, sans empêcher le déclarant de suivre et de corriger son propre incident | RG-05, RG-10, RG-11 |
| **A3** | **Affectation** : seul l'Analyste **assigné** passe en cours, résout, escalade et décide d'une demande de modification. Exception : la qualification d'un incident « Nouveau » est ouverte à tout Analyste (tri), dans la limite de A1 | Il peut lire les autres incidents dans la limite de A1 | RG-06, RG-12, RG-15 |
| **A4** | **Statut** : chaque action n'est possible que dans le bon état (ex. résoudre seulement si « En cours ») ; rien ne change sur un incident « Clôturé » ou « Rejeté » ; ni clôture ni rejet tant qu'une demande est en attente ; au plus une demande en attente | Correspond aux **gardes** Event-B | RG-01, RG-03, RG-13, RG-18 |
| **A5** | **Séparation des tâches** : un Responsable ne clôture pas un incident qu'il a déclaré ; celui qui décide d'une demande n'est jamais celui qui l'a faite (si l'analyste assigné est le demandeur, un Responsable décide) ; un Administrateur ne modifie pas son propre rôle ni sa propre habilitation | Évite l'auto-validation et l'élévation de privilèges | RG-07, RG-08, RG-12 |
| **A6** | **Environnement** : la session doit avoir validé la MFA | Aucune action sur les incidents sans MFA | ES-02 |
| **A7** | **Habilitation de l'analyste assigné** : on n'assigne un incident qu'à un Analyste dont l'habilitation est ≥ à sa classification ; un reclassement au-dessus de cette habilitation impose une réassignation dans la même action | L'analyste assigné peut toujours lire son incident | RG-17 |
| **A8** | **Classement « Secret »** : seul le Responsable SOC donne ou retire la classification « Secret » ; la proposition automatique ne propose jamais « Secret » ni « Public » | Le niveau le plus sensible reste une décision humaine | RG-16 |

---|---|---|
| **A1** | **No Read Up** : habilitation(utilisateur) ≥ classification(incident) | Aucune action, même la lecture, sur un incident trop classifié (seule exception : A2) |
| **A2** | **Propriété** : un Déclarant n'accède qu'aux incidents **qu'il a déclarés** ; pour ceux-ci, il voit toujours le statut et ce qu'il a lui-même fourni, quelle que soit la classification ; les éléments ajoutés par le SOC restent soumis à A1 | Bloque l'IDOR entre employés, sans empêcher le déclarant de suivre son propre incident |
| **A3** | **Affectation** : un Analyste ne **modifie** (passer en cours, résoudre, escalader) que les incidents **qui lui sont assignés** | Il peut lire les autres incidents dans la limite de A1 |
| **A4** | **Statut** : chaque action n'est possible que dans le bon état (ex. résoudre seulement si « En cours ») ; un incident « Clôturé » ou « Rejeté » n'est plus modifiable | Correspond aux **gardes** Event-B |
| **A5** | **Séparation des tâches** : un Responsable ne clôture pas un incident qu'il a lui-même déclaré ; un Administrateur ne modifie pas son propre rôle ni sa propre habilitation | Évite l'auto-validation et l'élévation de privilèges |
| **A6** | **Environnement** : la session doit avoir validé la MFA | Aucune action sur les incidents sans MFA |

---

## 4. Comment une décision est prise

```
Requête (utilisateur, action, incident)
        │
        ▼
1. Authentifié et MFA validée ? ──── non ──► REFUS (401)
        │ oui
        ▼
2. RBAC : le rôle a-t-il la permission ? ── non ──► REFUS (403) + journal d'audit
        │ oui
        ▼
3. ABAC : règles A1 à A5, A7 et A8 sur cet incident ? ── non ──► REFUS (403) + journal d'audit
        │ oui
        ▼
     AUTORISÉ
```

- **Refus par défaut** (Deny by Default) : tout ce qui n'est pas explicitement autorisé est refusé.
- **Chaque refus est enregistré** dans le journal d'audit : c'est aussi un signal de détection (ex. un utilisateur qui teste des identifiants d'incidents → tentative d'IDOR).
- Pour un incident non autorisé, l'API répond **404** plutôt que 403 en lecture de liste, pour ne pas révéler son existence. *(Choix à confirmer en phase 4.)*

---

## 5. Implémentation prévue (Spring Security)

| Concept | Rôle | Dans VigieSOC |
|---|---|---|
| **PEP** (Policy Enforcement Point, point d'application) | Intercepte la requête et applique la décision | `@PreAuthorize` sur les méthodes des services |
| **PDP** (Policy Decision Point, point de décision) | Évalue les règles | Un service central `IncidentAccessPolicy` (règles A1 à A5, A7, A8 ; A6 est vérifiée à l'authentification) |
| **PIP** (Policy Information Point, source d'attributs) | Fournit les attributs | L'utilisateur authentifié et l'incident chargé en base |

Exemple de forme attendue (le code définitif sera écrit pendant le développement, phase 4) :
```java
@PreAuthorize("hasAuthority('INCIDENT_RESOLVE') and @incidentAccessPolicy.canResolve(authentication, #incidentId)")
public IncidentDto resolve(UUID incidentId, ResolutionRequest request) { ... }
```
- `hasAuthority(...)` = **RBAC**
- `@incidentAccessPolicy.canResolve(...)` = **ABAC**
- Le contrôle est fait **côté serveur**, jamais seulement en masquant un bouton dans l'interface.

**Pourquoi pas un moteur externe** (OPA, Casbin) : il ajouterait un service et un langage de règles en plus. Un PDP écrit en Java est suffisant pour 8 règles, **testable avec JUnit** et **directement traçable avec le modèle Event-B**. → Fiche ADR à rédiger en phase 3 (architecture).

---

## 6. Lien avec le reste du projet

| Élément | Lien |
|---|---|
| **Event-B M0** (machine abstraite) | Cycle de vie : RG-01, RG-02, RG-03 |
| **Event-B M1** (1er raffinement) | Rôles, permissions (RBAC), affectation (A3) et séparation des tâches (A5) : RG-06, RG-07, RG-08 |
| **Event-B M2** (2e raffinement) | Habilitations et classification (A1, A7, A8), propriété (A2), demandes de modification et qualification : RG-04, RG-05, RG-09 à RG-18 |
| **Scénario S1 (IDOR)** | v0 : seul le RBAC est appliqué → l'analyste lit un incident non autorisé. v1 : RBAC + ABAC → bloqué et journalisé |
| **Tests** | Une matrice de tests « rôle × action × attributs » : chaque case de la section 2 et chaque règle A1 à A8 a au moins un test qui **autorise** et un test qui **refuse** |
| **Interface** | Boutons indisponibles affichés comme tels (ex. « Clôturer » réservé au Responsable) ; écran « Accès refusé » qui mentionne l'habilitation |

---

## 7. Explication pour le jury (environ 45 secondes)

> « Pour le contrôle d'accès, nous avons combiné deux modèles.
> Le **RBAC** définit ce que chaque rôle peut faire en général : un analyste peut résoudre un incident, un déclarant ne le peut pas.
> Mais le RBAC seul laisse une faille connue, l'**IDOR** : avec le bon rôle, on peut accéder à un objet qui ne nous concerne pas. Nous la démontrons sur la version vulnérable.
> Nous avons donc ajouté l'**ABAC**, qui décide objet par objet à partir d'attributs : l'habilitation de l'utilisateur doit être supérieure ou égale à la classification de l'incident, un déclarant ne voit que ses incidents, un analyste ne traite que ceux qui lui sont assignés, et on ne lui assigne jamais un incident plus classifié que son habilitation.
> Ces règles sont des **invariants de notre modèle Event-B, prouvés sous Rodin**, puis traduits dans Spring Security et vérifiés par des tests automatisés. »

---

## 8. Erreurs fréquentes à éviter
1. Vérifier les droits **seulement dans l'interface** (bouton masqué) : l'API reste attaquable directement.
2. Écrire `hasRole('ANALYSTE')` partout au lieu de permissions : le code devient rigide.
3. Disperser les règles ABAC dans les contrôleurs : elles doivent être **centralisées** dans le PDP pour être testées et auditées.
4. Oublier de **journaliser les refus** : on perd un signal de détection d'attaque.
5. Confondre **classification** (sensibilité de l'incident) et **gravité** (impact) : ce sont deux attributs différents.
