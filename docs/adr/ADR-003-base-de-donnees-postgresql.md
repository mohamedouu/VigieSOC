# ADR-003 — PostgreSQL pour la base de données

- **Date** : 28 décembre 2026
- **Statut** : Accepté

## Contexte
La base stocke des données fortement reliées : un incident a un déclarant, un analyste, des commentaires, des demandes de modification et une chronologie. Elle doit aussi :
1. servir de **dernière barrière** si une règle est oubliée dans le code ;
2. protéger le journal d'audit en **ajout seul** (ES-12) ;
3. chaque action et sa trace d'audit doivent être enregistrées **ensemble ou pas du tout** (transaction).

## Options envisagées
| Critère (poids) | PostgreSQL | MySQL | MongoDB |
|---|:-:|:-:|:-:|
| Sécurité et intégrité (30 %) | 5 | 4 | 4 |
| Maturité et écosystème (20 %) | 5 | 5 | 5 |
| Facilité de test et de preuve (20 %) | 5 | 4 | 3 |
| Adéquation au projet (20 %) | 5 | 4 | 2 |
| Coût et effort (10 %) | 4 | 4 | 4 |
| **Score pondéré** | **4,9** | **4,2** | **3,6** |

Notes de 1 à 5, estimées par l'équipe.

## Décision
Nous choisissons **PostgreSQL 18** (18.7 au 28 décembre 2026, supportée jusqu'au 14 novembre 2030).

**Pourquoi pas la version 19 ?** Elle est sortie le 19 novembre 2026 et n'a pas encore reçu de version corrective (19.0). Aucune de ses nouveautés n'est nécessaire ici : on préfère une version déjà corrigée plusieurs fois.

## Justification (pourquoi celle-ci et pas les autres)
- **Pourquoi PostgreSQL :** plusieurs règles de gestion deviennent des **contraintes de la base**, en plus du code :

  | Règle | Traduction dans PostgreSQL |
  |---|---|
  | RG-02 : Assigné ou En cours ⇒ un analyste | `CHECK (statut NOT IN ('ASSIGNE','EN_COURS') OR analyste_id IS NOT NULL)` |
  | RG-13 : au plus une demande en attente par incident | `CREATE UNIQUE INDEX … ON demande_modification (incident_id) WHERE statut = 'EN_ATTENTE'` |
  | ES-12 : journal en ajout seul | `GRANT SELECT, INSERT` seulement, sur le schéma `audit` |

  Ces trois règles ont été essayées sur une base de test : chaque opération interdite est refusée par la base elle-même.
- **Pourquoi pas MySQL :** solide, et capable de `CHECK` et de droits par table. Mais il n'a pas d'**index unique partiel** : RG-13 demanderait un contournement. De plus, un changement de structure (DDL) y valide automatiquement la transaction : une migration qui échoue au milieu ne s'annule pas entièrement, alors que PostgreSQL l'annule.
- **Pourquoi pas MongoDB :** adapté à des documents indépendants, alors que nos données sont reliées et qu'il n'a pas de clés étrangères. Ses transactions sur plusieurs documents demandent un groupe de réplication (replica set), une complexité inutile sur un seul PC.

## Conséquences
- **Avantages obtenus :** défense en profondeur (defense in depth) : la règle est vérifiée dans le code **et** dans la base.
- **Limites acceptées :** la base ne vérifie pas toutes les règles (par exemple l'ordre des transitions RG-01) ; elles restent dans le code et ses tests.
- **Ce qu'il faudra surveiller :**
  - **Deux comptes de base distincts** : un pour les migrations (propriétaire des tables), un pour l'application. Le propriétaire d'une table garde tous les droits dessus : l'application ne doit jamais l'utiliser.
  - Un super-utilisateur peut toujours modifier le journal : voir le point T1 de `securite/STRIDE.md`.
  - Deux écritures simultanées dans le journal ne doivent pas lire la même « dernière empreinte » : il faudra un verrou au moment du chaînage.

## Sources
- PostgreSQL, *Versioning Policy* : https://www.postgresql.org/support/versioning/
- PostgreSQL Wiki, *Transactional DDL* : https://wiki.postgresql.org/wiki/Transactional_DDL_in_PostgreSQL:_A_Competitive_Analysis
- MongoDB, *Transactions — Production Considerations* : https://www.mongodb.com/docs/manual/core/transactions-production-consideration/
