package ma.vigiesoc.incident;

import java.time.Clock;

import org.springframework.stereotype.Component;

import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** Trace chaque action deux fois : dans la chronologie de l'incident (BF-16) et dans le journal d'audit (ES-12). */
@Component
public class SuiviIncident {

    private final EvenementChronologieRepository chronologie;
    private final UtilisateurRepository utilisateurs;
    private final JournalAudit journal;
    private final Clock horloge;

    SuiviIncident(EvenementChronologieRepository chronologie, UtilisateurRepository utilisateurs, JournalAudit journal,
                  Clock horloge) {
        this.chronologie = chronologie;
        this.utilisateurs = utilisateurs;
        this.journal = journal;
        this.horloge = horloge;
    }

    /** « details » ne contient jamais de texte saisi : le journal d'audit n'est pas chiffré. */
    public void noter(Incident incident, TypeEvenement type, String description, ActionAudit action, String details) {
        noter(incident, type, description, null, null, action, details);
    }

    public void noter(Incident incident, TypeEvenement type, String description, String valeurAvant,
                      String valeurApres, ActionAudit action, String details) {
        // L'incident est écrit en base ici, avant le verrou du journal : toutes les transactions prennent les verrous
        // dans le même ordre, donc aucune attente croisée.
        chronologie.saveAndFlush(new EvenementChronologie(incident,
                utilisateurs.getReferenceById(UtilisateurConnecte.actuel().id()), type, description, valeurAvant,
                valeurApres, horloge.instant()));
        journal.succes(action, incident.getReference(), details);
    }

    /** Conséquence automatique d'une action déjà journalisée : dans la chronologie seulement, sans auteur. */
    public void ajouterEvenement(Incident incident, TypeEvenement type, String description) {
        chronologie.save(new EvenementChronologie(incident, null, type, description, null, null, horloge.instant()));
    }
}
