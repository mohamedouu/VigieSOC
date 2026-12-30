-- Journal d'audit en ajout seul, chaîné par hachage SHA-256 (ES-12).

CREATE TABLE audit.evenement (
    numero         bigint PRIMARY KEY,
    horodatage     timestamptz  NOT NULL,
    acteur         varchar(50),
    action         varchar(60)  NOT NULL,
    ressource      varchar(200) NOT NULL,
    resultat       varchar(10)  NOT NULL CHECK (resultat IN ('SUCCES', 'REFUS', 'ECHEC')),
    details        varchar(500),
    hash_precedent char(64)     NOT NULL,
    hash           char(64)     NOT NULL
);
CREATE INDEX evenement_horodatage ON audit.evenement (horodatage);

-- L'application peut seulement ajouter et lire : ni UPDATE, ni DELETE, ni TRUNCATE.
GRANT SELECT, INSERT ON audit.evenement TO vigiesoc_app;
