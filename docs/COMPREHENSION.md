# COMPRÉHENSION DU SUJET — VigieSOC

> Phase 0. Réponses aux questions du jury. Version 2 — 12 décembre 2026 (aligné sur le cahier des charges v1.3). Version 1 — 15 novembre 2026.

## 1. Pourquoi avons-nous choisi ce sujet ?
- **Il place la sécurité au cœur du système.** Une plateforme d'incidents contient des informations très sensibles : comptes compromis, adresses IP, preuves. Un attaquant qui y accède sait ce que l'organisation a détecté et ce qu'elle n'a pas vu. La sécurité n'y est donc pas un ajout, mais une condition d'existence.
- **Il permet de satisfaire naturellement les 3 exigences du module** (Avant / Après / Validation) : contrôle d'accès, injection, authentification, traçabilité et chaîne d'approvisionnement sont tous des risques réels pour ce type d'outil.
- **Il se prête à la spécification formelle** : le cycle de vie d'un incident est une machine à états avec des règles strictes, ce qui convient très bien à Event-B.
- **Il mobilise plusieurs modules du Master** : ingénierie logicielle, frameworks web, cryptographie, sécurité applicative, sécurité réseau, cloud, gouvernance et spécification formelle.
- **Il correspond à un métier réel** : la gestion des incidents est au cœur du travail des SOC et des CSIRT, dans les entreprises comme dans les administrations.
- Il est **complémentaire** du sujet 7 (Mini-SIEM) : le SIEM détecte, VigieSOC organise la réponse.

## 2. Quel besoin le projet satisfait-il ?
**Le problème** : dans beaucoup d'organisations, les incidents de cybersécurité sont suivis par e-mail ou dans des tableurs. Conséquences :
- **pas de confidentialité** : n'importe quel destinataire peut lire ou transférer les détails ;
- **pas de traçabilité** : impossible de savoir qui a fait quoi, et quand ;
- **pas de processus** : des incidents oubliés, des étapes sautées, aucune mesure des délais ;
- **pas de preuve** en cas d'audit ou d'enquête.

**Le besoin** : un outil qui garantit que chaque incident est traité selon un processus défini, que seules les personnes autorisées accèdent aux informations, et que chaque action est tracée de manière infalsifiable.

## 3. Quelle solution proposons-nous ?
**VigieSOC**, une plateforme web sécurisée de gestion des incidents, qui :
1. couvre le **cycle de vie complet** : déclaration, qualification, affectation, traitement, résolution, clôture ;
2. applique un **contrôle d'accès hybride RBAC + ABAC** (rôles + habilitations, propriété, affectation) ;
3. protège les comptes par **MFA** et les données par **chiffrement** ;
4. enregistre chaque action dans un **journal d'audit chaîné par hachage** ;
5. a un cycle de vie **spécifié et prouvé en Event-B** (Rodin) ;
6. **aide l'Analyste à qualifier** chaque incident avec des règles fondées sur des normes internationales (ENISA, NIST SP 800-61 / CISA, MITRE ATT&CK) ; l'Analyste garde le contrôle et valide ;
7. permet au déclarant de **corriger son incident par une demande de modification** tracée, sans effacer la déclaration d'origine ;
8. démontre sa sécurité par la démarche **Avant / Après / Validation** sur deux versions (v0-vulnerable et v1-secure) ;
9. en phase finale, si le temps le permet : une chaîne **DevSecOps** (contrôles de sécurité automatiques dans le pipeline) et la réception automatique des alertes de **Wazuh**.

## 4. Objectifs mesurables
| Objectif | Mesure de réussite |
|---|---|
| Cycle de vie conforme | 100 % des obligations de preuve Event-B déchargées ; transitions interdites refusées par l'API |
| Contrôle d'accès | Chaque permission et chaque règle ABAC couverte par un test qui autorise et un test qui refuse |
| Efficacité des contre-mesures | Les attaques prioritaires S1, S2 et S3 réussissent sur v0 et échouent sur v1 (S4 et S5 ensuite) |
| Aide à la qualification | Une proposition normée, avec la règle appliquée, pour chaque incident ; validée ou corrigée par l'Analyste |
| DevSecOps (phase finale) | Le pipeline bloque automatiquement une vulnérabilité critique (scénario S6) |
| Traçabilité | Toute altération du journal d'audit est détectée |
