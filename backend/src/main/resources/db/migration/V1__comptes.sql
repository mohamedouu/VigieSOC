-- Comptes, rôles et permissions (RBAC). Référence : securite/CONTROLE-ACCES.md, § 2.

CREATE TABLE app.role (
    code    varchar(30) PRIMARY KEY,
    libelle varchar(50) NOT NULL
);

CREATE TABLE app.permission (
    code        varchar(40) PRIMARY KEY,
    description varchar(120) NOT NULL
);

CREATE TABLE app.role_permission (
    role_code       varchar(30) NOT NULL REFERENCES app.role,
    permission_code varchar(40) NOT NULL REFERENCES app.permission,
    PRIMARY KEY (role_code, permission_code)
);

CREATE TABLE app.utilisateur (
    id                    uuid PRIMARY KEY,
    identifiant           varchar(50)  NOT NULL UNIQUE CHECK (identifiant = lower(identifiant)),
    nom_complet           varchar(100) NOT NULL,
    email                 varchar(254),
    role_code             varchar(30)  NOT NULL REFERENCES app.role,
    habilitation          varchar(20)  CHECK (habilitation IN ('PUBLIC', 'INTERNE', 'CONFIDENTIEL', 'SECRET')),
    actif                 boolean      NOT NULL,
    mot_de_passe_hache    varchar(200) NOT NULL,
    mot_de_passe_temporaire boolean    NOT NULL,
    mfa_active            boolean      NOT NULL,
    secret_totp           text,
    dernier_pas_totp      bigint,
    tentatives_echouees   integer      NOT NULL,
    echecs_mfa            integer      NOT NULL,
    verrouille_jusqua     timestamptz,
    cree_le               timestamptz  NOT NULL,
    version               bigint       NOT NULL,
    CHECK (NOT mfa_active OR secret_totp IS NOT NULL)
);

INSERT INTO app.role (code, libelle) VALUES
    ('DECLARANT', 'Déclarant'),
    ('ANALYSTE', 'Analyste SOC'),
    ('RESPONSABLE', 'Responsable SOC'),
    ('ADMINISTRATEUR', 'Administrateur'),
    ('AUDITEUR', 'Auditeur');

INSERT INTO app.permission (code, description) VALUES
    ('INCIDENT_CREATE', 'Déclarer un incident'),
    ('INCIDENT_READ', 'Consulter un incident'),
    ('COMMENT_CREATE', 'Commenter un incident'),
    ('MODIFICATION_REQUEST', 'Demander une modification de son incident'),
    ('INCIDENT_QUALIFY', 'Valider ou corriger la proposition de qualification'),
    ('MODIFICATION_DECIDE', 'Accepter ou refuser une demande de modification'),
    ('INCIDENT_START', 'Passer un incident en cours'),
    ('INCIDENT_RESOLVE', 'Résoudre un incident'),
    ('INCIDENT_ESCALATE', 'Escalader un incident'),
    ('INCIDENT_ASSIGN', 'Assigner ou réassigner un incident'),
    ('INCIDENT_REJECT', 'Rejeter un incident (faux positif)'),
    ('INCIDENT_CLOSE', 'Clôturer un incident'),
    ('INCIDENT_CLASSIFY_SECRET', 'Classer un incident Secret'),
    ('USER_MANAGE', 'Gérer les comptes, les rôles et les habilitations'),
    ('AUDIT_READ', 'Consulter le journal d''audit'),
    ('AUDIT_VERIFY', 'Vérifier l''intégrité du journal d''audit');

INSERT INTO app.role_permission (role_code, permission_code) VALUES
    ('DECLARANT', 'INCIDENT_CREATE'),
    ('DECLARANT', 'INCIDENT_READ'),
    ('DECLARANT', 'COMMENT_CREATE'),
    ('DECLARANT', 'MODIFICATION_REQUEST'),

    ('ANALYSTE', 'INCIDENT_CREATE'),
    ('ANALYSTE', 'INCIDENT_READ'),
    ('ANALYSTE', 'COMMENT_CREATE'),
    ('ANALYSTE', 'MODIFICATION_REQUEST'),
    ('ANALYSTE', 'INCIDENT_QUALIFY'),
    ('ANALYSTE', 'MODIFICATION_DECIDE'),
    ('ANALYSTE', 'INCIDENT_START'),
    ('ANALYSTE', 'INCIDENT_RESOLVE'),
    ('ANALYSTE', 'INCIDENT_ESCALATE'),

    ('RESPONSABLE', 'INCIDENT_CREATE'),
    ('RESPONSABLE', 'INCIDENT_READ'),
    ('RESPONSABLE', 'COMMENT_CREATE'),
    ('RESPONSABLE', 'MODIFICATION_REQUEST'),
    ('RESPONSABLE', 'INCIDENT_QUALIFY'),
    ('RESPONSABLE', 'MODIFICATION_DECIDE'),
    ('RESPONSABLE', 'INCIDENT_ASSIGN'),
    ('RESPONSABLE', 'INCIDENT_REJECT'),
    ('RESPONSABLE', 'INCIDENT_CLOSE'),
    ('RESPONSABLE', 'INCIDENT_CLASSIFY_SECRET'),

    ('ADMINISTRATEUR', 'USER_MANAGE'),

    ('AUDITEUR', 'AUDIT_READ'),
    ('AUDITEUR', 'AUDIT_VERIFY');

-- Moindre privilège : l'application lit les rôles mais ne peut pas les modifier ; elle ne supprime rien.
GRANT SELECT ON app.role, app.permission, app.role_permission TO vigiesoc_app;
GRANT SELECT, INSERT, UPDATE ON app.utilisateur TO vigiesoc_app;
