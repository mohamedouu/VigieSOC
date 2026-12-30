-- Incidents, qualification et demandes de modification.
-- Les colonnes « text » contiennent des valeurs chiffrées par l'application (AES-256-GCM, ES-10).

CREATE SEQUENCE app.numero_incident;

CREATE TABLE app.technique_mitre (
    identifiant varchar(12) PRIMARY KEY,
    nom         varchar(80) NOT NULL
);

INSERT INTO app.technique_mitre (identifiant, nom) VALUES
    ('T1566', 'Phishing'),
    ('T1204', 'User Execution'),
    ('T1486', 'Data Encrypted for Impact'),
    ('T1078', 'Valid Accounts'),
    ('T1110', 'Brute Force'),
    ('T1498', 'Network Denial of Service'),
    ('T1595', 'Active Scanning');

CREATE TABLE app.incident (
    id                   uuid PRIMARY KEY,
    reference            varchar(20)  NOT NULL UNIQUE,
    titre                varchar(150) NOT NULL,
    description          text         NOT NULL,
    elements_techniques  text,
    nature_declaree      varchar(40),
    fichiers_chiffres    boolean      NOT NULL,
    impact_fonctionnel   varchar(20),
    impact_information   varchar(40),
    recuperabilite       varchar(20),
    source               varchar(20)  NOT NULL,
    categorie            varchar(40),
    gravite              varchar(20),
    classification       varchar(20)  NOT NULL,
    statut               varchar(20)  NOT NULL,
    declarant_id         uuid REFERENCES app.utilisateur,
    analyste_id          uuid REFERENCES app.utilisateur,
    resolu_par_id        uuid REFERENCES app.utilisateur,
    cloture_par_id       uuid REFERENCES app.utilisateur,
    date_declaration     timestamptz  NOT NULL,
    date_resolution      timestamptz,
    date_cloture         timestamptz,
    escalade_le          timestamptz,
    derniere_activite    timestamptz  NOT NULL,
    compte_rendu         text,
    motif_rejet          text,
    version              bigint       NOT NULL,

    CONSTRAINT incident_statut CHECK (statut IN
        ('NOUVEAU', 'QUALIFIE', 'ASSIGNE', 'EN_COURS', 'RESOLU', 'CLOTURE', 'REJETE')),
    CONSTRAINT incident_classification CHECK (classification IN ('PUBLIC', 'INTERNE', 'CONFIDENTIEL', 'SECRET')),
    CONSTRAINT incident_gravite CHECK (gravite IN ('CRITIQUE', 'ELEVEE', 'MOYENNE', 'FAIBLE', 'INFO')),
    CONSTRAINT incident_source CHECK (source IN ('DECLARATION', 'WAZUH')),
    CONSTRAINT incident_nature CHECK (nature_declaree IN
        ('ABUSIVE_CONTENT', 'MALICIOUS_CODE', 'INFORMATION_GATHERING', 'INTRUSION_ATTEMPTS', 'INTRUSIONS',
         'AVAILABILITY', 'INFORMATION_CONTENT_SECURITY', 'FRAUD', 'VULNERABLE', 'OTHER')),
    CONSTRAINT incident_categorie CHECK (categorie IN
        ('ABUSIVE_CONTENT', 'MALICIOUS_CODE', 'INFORMATION_GATHERING', 'INTRUSION_ATTEMPTS', 'INTRUSIONS',
         'AVAILABILITY', 'INFORMATION_CONTENT_SECURITY', 'FRAUD', 'VULNERABLE', 'OTHER', 'TEST')),
    CONSTRAINT incident_impact_fonctionnel CHECK (impact_fonctionnel IN ('AUCUN', 'FAIBLE', 'IMPORTANT', 'CRITIQUE')),
    CONSTRAINT incident_impact_information CHECK (impact_information IN
        ('AUCUNE', 'SUSPECTE', 'DONNEES_PERSONNELLES', 'DONNEES_INTERNES_SENSIBLES', 'IDENTIFIANTS_ADMIN',
         'DESTRUCTION')),
    CONSTRAINT incident_recuperabilite CHECK (recuperabilite IN ('REGULIERE', 'AVEC_RENFORT', 'ETENDUE', 'IMPOSSIBLE')),

    -- RG-02 : un incident Assigné ou En cours a toujours un analyste responsable
    CONSTRAINT rg_02_analyste_obligatoire CHECK (statut NOT IN ('ASSIGNE', 'EN_COURS') OR analyste_id IS NOT NULL),
    -- RG-07 : on ne clôture ni un incident qu'on a déclaré, ni un incident qu'on a résolu
    CONSTRAINT rg_07_separation_des_taches CHECK
        (cloture_par_id IS NULL OR (cloture_par_id IS DISTINCT FROM declarant_id
                                    AND cloture_par_id IS DISTINCT FROM resolu_par_id)),
    -- RG-09 : un incident non qualifié est Confidentiel
    CONSTRAINT rg_09_confidentiel_par_defaut CHECK (statut <> 'NOUVEAU' OR classification = 'CONFIDENTIEL'),
    -- Gravité et catégorie sont vides jusqu'à la qualification, puis toujours remplies
    CONSTRAINT qualification_complete CHECK
        ((statut = 'NOUVEAU') = (gravite IS NULL) AND (statut = 'NOUVEAU') = (categorie IS NULL)),
    -- Un incident déclaré a un déclarant ; un incident créé par une alerte n'en a pas
    CONSTRAINT declarant_selon_source CHECK ((source = 'DECLARATION') = (declarant_id IS NOT NULL))
);

CREATE INDEX incident_declarant ON app.incident (declarant_id);
CREATE INDEX incident_analyste_statut ON app.incident (analyste_id, statut);
CREATE INDEX incident_derniere_activite ON app.incident (derniere_activite DESC);

CREATE TABLE app.incident_technique (
    incident_id           uuid        NOT NULL REFERENCES app.incident,
    technique_identifiant varchar(12) NOT NULL REFERENCES app.technique_mitre,
    PRIMARY KEY (incident_id, technique_identifiant)
);

CREATE TABLE app.commentaire (
    id            uuid PRIMARY KEY,
    incident_id   uuid        NOT NULL REFERENCES app.incident,
    auteur_id     uuid        NOT NULL REFERENCES app.utilisateur,
    contenu       text        NOT NULL,
    date_creation timestamptz NOT NULL
);
CREATE INDEX commentaire_incident ON app.commentaire (incident_id, date_creation);

CREATE TABLE app.evenement_chronologie (
    id           uuid PRIMARY KEY,
    incident_id  uuid         NOT NULL REFERENCES app.incident,
    auteur_id    uuid REFERENCES app.utilisateur,
    type         varchar(40)  NOT NULL,
    description  varchar(300) NOT NULL,
    valeur_avant text,
    valeur_apres text,
    date         timestamptz  NOT NULL
);
CREATE INDEX evenement_chronologie_incident ON app.evenement_chronologie (incident_id, date);

CREATE TABLE app.indicateur (
    id          uuid PRIMARY KEY,
    incident_id uuid        NOT NULL REFERENCES app.incident,
    type        varchar(50) NOT NULL,
    valeur      text        NOT NULL
);
CREATE INDEX indicateur_incident ON app.indicateur (incident_id);

-- Une seule proposition par incident : elle est recalculée tant qu'elle n'est pas décidée
CREATE TABLE app.proposition_qualification (
    id                       uuid PRIMARY KEY,
    incident_id              uuid         NOT NULL UNIQUE REFERENCES app.incident,
    categorie                varchar(40)  NOT NULL,
    gravite                  varchar(20)  NOT NULL,
    classification           varchar(20)  NOT NULL,
    technique_identifiant    varchar(12) REFERENCES app.technique_mitre,
    regles_appliquees        varchar(500) NOT NULL,
    statut                   varchar(20)  NOT NULL CHECK (statut IN ('PROPOSEE', 'VALIDEE', 'CORRIGEE')),
    justification_correction text,
    date_calcul              timestamptz  NOT NULL,
    date_decision            timestamptz,
    valide_par_id            uuid REFERENCES app.utilisateur,
    -- RG-16 : ni Secret ni Public ne sont proposés automatiquement
    CONSTRAINT rg_16_jamais_propose CHECK (classification IN ('INTERNE', 'CONFIDENTIEL')),
    -- RG-15 : une correction est toujours justifiée
    CONSTRAINT rg_15_correction_justifiee CHECK (statut <> 'CORRIGEE' OR justification_correction IS NOT NULL)
);

CREATE TABLE app.demande_modification (
    id              uuid PRIMARY KEY,
    incident_id     uuid        NOT NULL REFERENCES app.incident,
    demandeur_id    uuid        NOT NULL REFERENCES app.utilisateur,
    champ           varchar(30) NOT NULL CHECK (champ IN
        ('TITRE', 'DESCRIPTION', 'NATURE_DECLAREE', 'ELEMENTS_TECHNIQUES', 'IMPACT_FONCTIONNEL', 'IMPACT_INFORMATION')),
    ancienne_valeur text,
    nouvelle_valeur text        NOT NULL,
    justification   text        NOT NULL,
    statut          varchar(20) NOT NULL CHECK (statut IN ('EN_ATTENTE', 'ACCEPTEE', 'REFUSEE')),
    motif_refus     text,
    date_demande    timestamptz NOT NULL,
    date_decision   timestamptz,
    decideur_id     uuid REFERENCES app.utilisateur,
    -- RG-12 : celui qui décide n'est jamais celui qui demande
    CONSTRAINT rg_12_decideur_different CHECK (decideur_id IS DISTINCT FROM demandeur_id),
    -- RG-14 : un refus est toujours motivé
    CONSTRAINT rg_14_refus_motive CHECK (statut <> 'REFUSEE' OR motif_refus IS NOT NULL)
);
CREATE INDEX demande_incident ON app.demande_modification (incident_id, date_demande);
-- RG-13 : au plus une demande en attente par incident
CREATE UNIQUE INDEX rg_13_une_demande_en_attente ON app.demande_modification (incident_id) WHERE statut = 'EN_ATTENTE';

-- Moindre privilège : aucun DELETE ; commentaires, chronologie et indicateurs en ajout seul
GRANT USAGE ON SEQUENCE app.numero_incident TO vigiesoc_app;
GRANT SELECT ON app.technique_mitre TO vigiesoc_app;
GRANT SELECT, INSERT, UPDATE ON app.incident, app.proposition_qualification, app.demande_modification TO vigiesoc_app;
GRANT SELECT, INSERT ON app.incident_technique, app.commentaire, app.evenement_chronologie, app.indicateur
    TO vigiesoc_app;
