# DESIGN — VigieSOC

> Version 1 — 30 décembre 2026. Aligné sur le cahier des charges v1.4 et les écrans E01 à E12 (`docs/VISION.md`, § 7).
> Ce document est la référence de toute l'interface. Un écran codé doit respecter ces règles et les maquettes `design/maquettes/maquettes.html` (12 écrans, 21 vues, à ouvrir dans un navigateur).

## 1. Principes
**Utilisateurs :** surtout des analystes, plusieurs heures par jour, sur un écran d'ordinateur. Il faut lire vite et ne pas se tromper.

1. **La couleur est rare** : environ 95 % de gris et de blanc. Elle signale une action, un statut ou une gravité.
2. **Icône + mot**, jamais la couleur seule : l'interface reste lisible pour une personne daltonienne.
3. **Une seule action principale par écran.**
4. **On cache ce que l'utilisateur ne peut pas faire.** Ce n'est qu'un confort : le vrai contrôle est toujours fait par le serveur (ES-05).
5. **Simple d'abord** : 6 modèles de page, réutilisés partout.

## 2. Couleurs, formes et polices (tokens)
```css
:root {
  --bg-page: #fafafa;      --bg-surface: #ffffff;   --bg-sidebar: #f4f4f5;
  --bg-hover: #f4f4f5;     --bg-active: #e4e4e7;
  --border: #e8e8ea;       --border-strong: #d4d4d8;
  --text-primary: #18181b; --text-secondary: #52525b; --text-tertiary: #71717a;

  --accent: #1f4e8c;       --accent-hover: #183e70; --accent-subtle: #eef3fa;

  --danger: #dc2626;       --danger-subtle: #fef2f2;
  --warning: #b45309;      --warning-subtle: #fffbeb;
  --success: #15803d;      --success-subtle: #f0fdf4;

  --radius-sm: 4px;        --radius: 6px;           --radius-lg: 8px;
  --shadow-float: 0 1px 2px rgba(0,0,0,.04), 0 8px 24px rgba(0,0,0,.08);

  --font-sans: "Geist", "IBM Plex Sans", system-ui, sans-serif;
  --font-mono: "Geist Mono", "IBM Plex Mono", ui-monospace, monospace;
}
```
- **Tailles de texte :** 12, 13, 14, 16, 20, 24 px. Interface en 13–14 px. Graisses 400, 500, 600.
- **Espacements :** multiples de 4 px (4, 8, 12, 16, 24, 32, 48).
- **Police mono** pour les données techniques : identifiant d'incident, adresse IP, technique ATT&CK, empreinte, date et heure.
- **Ombre** seulement pour ce qui flotte : menu, fenêtre, message court.
- Les polices et les icônes sont **servies par l'application**, jamais chargées depuis un site extérieur : c'est nécessaire pour la Content Security Policy stricte (ES-07).

## 3. Icônes, gravité, statut, classification
Une seule bibliothèque : **Phosphor Icons** (licence MIT), taille 16 px.

| Gravité | Icône | Couleur | | Statut | Icône | Couleur |
|---|---|---|---|---|---|---|
| Critique | WarningOctagon (plein) | `#dc2626` | | Nouveau | CircleDashed | `#71717a` |
| Élevée | CellSignalFull | `#ea580c` | | Qualifié | Circle | `#52525b` |
| Moyenne | CellSignalMedium | `#b45309` | | Assigné | UserCircle | `#1f4e8c` |
| Faible | CellSignalLow | `#71717a` | | En cours | CircleHalf (plein) | `#b45309` |
| Info | Info | `#71717a` | | Résolu | CheckCircle (plein) | `#15803d` |
| | | | | Clôturé | CheckCircle (plein) | `#71717a` |
| | | | | Rejeté | XCircle (plein) | `#71717a` |

**Classification** : cadenas + mot en capitales, sans couleur, pour ne jamais la confondre avec la gravité.
- PUBLIC, INTERNE : texte gris ;
- CONFIDENTIEL : texte sombre, bordure fine ;
- SECRET : fond `#18181b`, texte blanc.

## 4. Coquille de l'application
- **Barre latérale** de 240 px : nom du produit, menu filtré par rôle, puis le nom, le rôle et le bouton de déconnexion en bas.
- **Zone de contenu** : fil d'Ariane, titre, action principale à droite, puis le contenu.
- Largeur minimale : 1280 px (ENF-02).

| Rôle | Entrées du menu |
|---|---|
| Déclarant | Tableau de bord, Mes incidents |
| Analyste | Tableau de bord, Incidents, Mes incidents |
| Responsable | Tableau de bord, Incidents |
| Administrateur | Tableau de bord, Utilisateurs |
| Auditeur | Tableau de bord, Journal d'audit |

## 5. Les écrans
| Écran | Modèle | Action principale | Contenu essentiel |
|---|---|---|---|
| **E01** Connexion | Formulaire centré, 2 étapes | Se connecter | Identifiant et mot de passe, puis code à 6 chiffres ; message d'erreur unique (ES-03) |
| **E02** Enrôlement MFA | Formulaire | Activer | QR code, clé en texte, champ du code |
| **E03** Tableau de bord | Tableau de bord | — | 3 ou 4 chiffres selon le rôle, puis la liste « À traiter » |
| **E04** Incidents | Liste | Déclarer un incident | Filtres (statut, gravité, classification, catégorie), recherche, tableau, pagination |
| **E05** Déclaration | Formulaire | Envoyer la déclaration | Titre, description, éléments techniques, questions Q1 à Q3 |
| **E06** Détail | Détail | Selon le statut et le rôle (§ 6) | À gauche : description, activité et commentaires ; à droite : propriétés |
| **E07** Qualification | Fenêtre dans E06 | Valider la qualification | Proposition, **règle appliquée** (ENF-07), Q4 ; justification obligatoire si on corrige |
| **E08** Demande de modification | Fenêtre dans E06 | Envoyer, ou Accepter / Refuser | Valeur avant et après, justification ; motif obligatoire pour un refus |
| **E09** Affectation, escalade | Fenêtre dans E06 | Assigner | Seulement les analystes assez habilités (RG-17) |
| **E10** Journal d'audit | Liste | Vérifier l'intégrité | Date, utilisateur, action, ressource, résultat ; bandeau vert ou rouge après vérification |
| **E11** Utilisateurs | Liste + fenêtre | Créer un compte | Nom, rôle, habilitation, état, MFA |
| **E12** Pages système | Message centré | Retour | Accès refusé, introuvable, session expirée |

E07, E08 et E09 sont des **fenêtres** de l'écran E06, et non des pages : moins de code, et l'incident reste visible.

## 6. Action principale de l'écran E06
| Statut | Analyste | Responsable |
|---|---|---|
| Nouveau | Qualifier | Qualifier |
| Qualifié | — | Assigner (Rejeter en second) |
| Assigné | Démarrer (si assigné à lui) | Réassigner |
| En cours | Marquer comme résolu (Escalader en second) | Réassigner |
| Résolu | — | Clôturer (sauf s'il l'a déclaré ou résolu, RG-07) |
| Clôturé, Rejeté | — | — |

Le Déclarant voit « Demander une modification » tant que l'incident est ouvert et qu'aucune demande n'est en attente (RG-13).

**Action impossible à cause d'une demande en attente (RG-18) :** le bouton est désactivé, avec la raison écrite à côté : « Une demande de modification est en attente ».

## 7. États et textes
| État | Règle |
|---|---|
| Chargement | Lignes grises à la place du contenu |
| Vide | Une phrase + une action : « Aucun incident ne correspond à ces filtres. » → « Effacer les filtres » |
| Erreur | Ce qui s'est passé et quoi faire, **sans détail technique** (ES-13) |
| Accès refusé | « Cette page n'existe pas ou vous n'y avez pas accès. » : on ne révèle pas que l'incident existe |
| Succès | Message court en bas de l'écran |

- Boutons au verbe à l'infinitif : « Assigner », « Clôturer ».
- Dates complètes : `30/12/2026 14:32`.
- Une action définitive (rejeter, clôturer) demande une confirmation.

## 8. Accessibilité (WCAG 2.2, niveau AA)
- Contraste d'au moins 4,5:1 pour le texte et 3:1 pour les icônes utiles. Sur le fond de la barre latérale, utiliser `--text-secondary` et non `--text-tertiary` (4,4:1 seulement).
- Tout est utilisable au clavier ; le focus est visible (contour de 2 px, couleur `--accent`).
- Chaque champ a son libellé, et l'erreur est écrite sous le champ.

## 9. À ne pas faire
Dégradés, violet, cartes ombrées, gros blocs de couleur, coins arrondis de plus de 8 px, émojis, texte publicitaire, faux texte (« lorem ipsum »), statut animé, plus d'une action principale par écran.

## 10. Vérification d'un écran
1. Voit-on tout de suite l'information ou l'action la plus importante ?
2. Chaque statut et chaque gravité ont-ils une icône **et** un mot ?
3. Les états chargement, vide, erreur et accès refusé existent-ils ?
4. L'écran est-il utilisable au clavier ?
5. Un utilisateur sans droit voit-il quelque chose qu'il ne devrait pas voir ?
