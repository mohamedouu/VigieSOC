# Modèle de contrôle d'accès de VigieSOC : RBAC + ABAC

> Version 1 — 14 novembre 2026. Document de référence pour le code, le modèle Event-B, les tests et la soutenance.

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
| `INCIDENT_QUALIFY` (qualifier) | | ✅ | ✅ | | |
| `INCIDENT_START` (passer en cours) | | ✅ | ✅ | | |
| `INCIDENT_RESOLVE` (résoudre) | | ✅ | ✅ | | |
| `INCIDENT_ESCALATE` (escalader) | | ✅ | | | |
| `INCIDENT_ASSIGN` (assigner) | | | ✅ | | |
| `INCIDENT_REJECT` (rejeter, faux positif) | | | ✅ | | |
| `INCIDENT_CLOSE` (clôturer) | | | ✅ | | |
| `USER_MANAGE` (comptes, rôles, habilitations) | | | | ✅ | |
| `AUDIT_READ` / `AUDIT_VERIFY` (journal d'audit) | | | | | ✅ |

Principes appliqués :
- **Moindre privilège** (Least Privilege) : chaque rôle n'a que les permissions nécessaires.
- **Séparation des tâches** (Separation of Duties) : l'Administrateur gère les comptes mais **ne lit aucun incident** ; l'Auditeur lit le journal mais **ne modifie rien**.
- Le code vérifie des **permissions**, jamais des noms de rôles : on peut modifier un rôle sans toucher au code.

---

## 3. Couche 2 — ABAC : les attributs et les règles

### 3.1 Les attributs utilisés
| Catégorie | Attributs |
|---|---|
| **Sujet** (l'utilisateur) | identifiant, rôle, habilitation (Public < Interne < Confidentiel < Secret) |
| **Ressource** (l'incident) | classification, statut, déclarant, analyste assigné |
| **Action** | la permission demandée (ex. `INCIDENT_RESOLVE`) |
| **Environnement** (le contexte) | MFA validée dans la session, compte actif |

### 3.2 Les règles
| # | Règle | Effet |
|---|---|---|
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
3. ABAC : règles A1 à A5 sur cet incident ? ── non ──► REFUS (403) + journal d'audit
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
| **PDP** (Policy Decision Point, point de décision) | Évalue les règles | Un service central `IncidentAccessPolicy` (règles A1 à A5) |
| **PIP** (Policy Information Point, source d'attributs) | Fournit les attributs | L'utilisateur authentifié et l'incident chargé en base |

Exemple de forme attendue (le code définitif sera écrit en phase 5) :
```java
@PreAuthorize("hasAuthority('INCIDENT_RESOLVE') and @incidentAccessPolicy.canResolve(authentication, #incidentId)")
public IncidentDto resolve(UUID incidentId, ResolutionRequest request) { ... }
```
- `hasAuthority(...)` = **RBAC**
- `@incidentAccessPolicy.canResolve(...)` = **ABAC**
- Le contrôle est fait **côté serveur**, jamais seulement en masquant un bouton dans l'interface.

**Pourquoi pas un moteur externe** (OPA, Casbin) : il ajouterait un service et un langage de règles en plus. Un PDP écrit en Java est suffisant pour 6 règles, **testable avec JUnit** et **directement traçable avec le modèle Event-B**. → Fiche ADR à rédiger en phase 4.

---

## 6. Lien avec le reste du projet

| Élément | Lien |
|---|---|
| **Event-B M1** (1er raffinement) | Modélise le **RBAC** : rôles, permissions, affectation |
| **Event-B M2** (2e raffinement) | Modélise l'**ABAC** : habilitations, classification, propriété (invariant `inv4`) |
| **Scénario S1 (IDOR)** | v0 : seul le RBAC est appliqué → l'analyste lit un incident non autorisé. v1 : RBAC + ABAC → bloqué et journalisé |
| **Tests** | Une matrice de tests « rôle × action × attributs » : chaque case de la section 2 et chaque règle de la section 3 a au moins un test qui **autorise** et un test qui **refuse** |
| **Interface** | Boutons indisponibles affichés comme tels (ex. « Clôturer » réservé au Responsable) ; écran « Accès refusé » qui mentionne l'habilitation |

---

## 7. Explication pour le jury (environ 45 secondes)

> « Pour le contrôle d'accès, nous avons combiné deux modèles.
> Le **RBAC** définit ce que chaque rôle peut faire en général : un analyste peut résoudre un incident, un déclarant ne le peut pas.
> Mais le RBAC seul laisse une faille connue, l'**IDOR** : avec le bon rôle, on peut accéder à un objet qui ne nous concerne pas. Nous la démontrons sur la version vulnérable.
> Nous avons donc ajouté l'**ABAC**, qui décide objet par objet à partir d'attributs : l'habilitation de l'utilisateur doit être supérieure ou égale à la classification de l'incident, un déclarant ne voit que ses incidents, un analyste ne modifie que ceux qui lui sont assignés.
> Ces règles sont des **invariants de notre modèle Event-B, prouvés sous Rodin**, puis traduits dans Spring Security et vérifiés par des tests automatisés. »

---

## 8. Erreurs fréquentes à éviter
1. Vérifier les droits **seulement dans l'interface** (bouton masqué) : l'API reste attaquable directement.
2. Écrire `hasRole('ANALYSTE')` partout au lieu de permissions : le code devient rigide.
3. Disperser les règles ABAC dans les contrôleurs : elles doivent être **centralisées** dans le PDP pour être testées et auditées.
4. Oublier de **journaliser les refus** : on perd un signal de détection d'attaque.
5. Confondre **classification** (sensibilité de l'incident) et **gravité** (impact) : ce sont deux attributs différents.
