-- Réinitialisation d'un compte par l'Administrateur (BF-28) : les sessions ouvertes avant cet instant sont fermées.

ALTER TABLE app.utilisateur ADD COLUMN sessions_fermees_avant timestamptz;
