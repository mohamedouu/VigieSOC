package ma.vigiesoc.acces;

import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.commun.IntrouvableException;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.demande.DemandeModification;
import ma.vigiesoc.demande.DemandeModificationRepository;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.utilisateur.ModificationCompteRequete;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/**
 * Point de décision ABAC (PDP) : toutes les règles par objet sont ici (securite/CONTROLE-ACCES.md, § 3).
 * Chaque méthode renvoie vrai, ou lève {@link AccesRefuseException} avec la règle qui refuse. La règle A4 (statut)
 * est dans l'entité {@link Incident} ; la règle A6 (MFA) est garantie par la session.
 */
@Component("incidentAccessPolicy")
public class IncidentAccessPolicy {

    private final IncidentRepository incidents;
    private final DemandeModificationRepository demandes;
    private final UtilisateurRepository utilisateurs;

    IncidentAccessPolicy(IncidentRepository incidents, DemandeModificationRepository demandes,
                         UtilisateurRepository utilisateurs) {
        this.incidents = incidents;
        this.demandes = demandes;
        this.utilisateurs = utilisateurs;
    }

    // --- Lecture ---

    /** A1 et A2 (RG-04, RG-05). */
    public boolean peutLire(UtilisateurConnecte u, UUID incidentId) {
        chargerLisible(u, incidentId, ActionAudit.INCIDENT_LECTURE);
        return true;
    }

    /** A1 (RG-04) : ce que le SOC a ajouté, même pour le déclarant de l'incident. */
    public boolean peutLireAnalyse(UtilisateurConnecte u, UUID incidentId) {
        chargerHabilite(u, incidentId, ActionAudit.INCIDENT_LECTURE);
        return true;
    }

    /** A1 (RG-04) : sinon, la vue est limitée (RG-05). */
    public boolean voitAnalyse(UtilisateurConnecte u, Incident incident) {
        return u.habilitation() != null && u.habilitation().couvre(incident.getClassification());
    }

    /** A1 et A2 : filtre ajouté à la requête de chaque liste et de chaque compteur. */
    public Specification<Incident> visiblesPar(UtilisateurConnecte u) {
        Specification<Incident> siens = (incident, requete, cb) ->
                cb.equal(incident.get("declarant").get("id"), u.id());
        return estSoc(u) ? siens.or(analyseLisiblePar(u)) : siens;
    }

    /** A1 : la même règle que {@link #voitAnalyse}, pour une requête. */
    public Specification<Incident> analyseLisiblePar(UtilisateurConnecte u) {
        return (incident, requete, cb) ->
                incident.get("classification").in(NiveauClassification.lisiblesAvec(u.habilitation()));
    }

    // --- Tri ---

    /** A1 (RG-04) : tout membre du SOC habilité peut trier un incident « Nouveau » (RG-06, RG-15). */
    public boolean peutRecalculer(UtilisateurConnecte u, UUID incidentId) {
        chargerHabilite(u, incidentId, ActionAudit.PROPOSITION_RECALCULEE);
        return true;
    }

    /** A1 (RG-04, RG-15) et A8 (RG-16). */
    public boolean peutQualifier(UtilisateurConnecte u, UUID incidentId, NiveauClassification niveau) {
        Incident incident = chargerHabilite(u, incidentId, ActionAudit.QUALIFICATION_VALIDEE);
        exigerDroitSecret(u, niveau, ActionAudit.QUALIFICATION_VALIDEE, incident);
        return true;
    }

    // --- Traitement ---

    /** A1 et A7 (RG-17) : seulement à un analyste actif dont l'habilitation couvre la classification. */
    public boolean peutAffecter(UtilisateurConnecte u, UUID incidentId, UUID analysteId) {
        Incident incident = chargerHabilite(u, incidentId, ActionAudit.INCIDENT_ASSIGNE);
        exigerAnalysteHabilite(analysteId, incident.getClassification(), ActionAudit.INCIDENT_ASSIGNE, incident);
        return true;
    }

    /** A1 et A3 (RG-06). */
    public boolean peutDemarrer(UtilisateurConnecte u, UUID incidentId) {
        return estAnalysteAssigne(u, incidentId, ActionAudit.INCIDENT_DEMARRE);
    }

    /** A1 et A3 (RG-06). */
    public boolean peutEscalader(UtilisateurConnecte u, UUID incidentId) {
        return estAnalysteAssigne(u, incidentId, ActionAudit.INCIDENT_ESCALADE);
    }

    /** A1 et A3 (RG-06). */
    public boolean peutResoudre(UtilisateurConnecte u, UUID incidentId) {
        return estAnalysteAssigne(u, incidentId, ActionAudit.INCIDENT_RESOLU);
    }

    /** A1 et A3 : l'analyse appartient à l'analyste assigné. */
    public boolean peutAjouterIndicateur(UtilisateurConnecte u, UUID incidentId) {
        return estAnalysteAssigne(u, incidentId, ActionAudit.INDICATEUR_AJOUTE);
    }

    /** A1 (RG-04). */
    public boolean peutRejeter(UtilisateurConnecte u, UUID incidentId) {
        chargerHabilite(u, incidentId, ActionAudit.INCIDENT_REJETE);
        return true;
    }

    /** A1 et A5 (RG-07) : ni l'incident qu'on a déclaré, ni celui qu'on a résolu. */
    public boolean peutCloturer(UtilisateurConnecte u, UUID incidentId) {
        Incident incident = chargerHabilite(u, incidentId, ActionAudit.INCIDENT_CLOTURE);
        exiger(!incident.estDeclarePar(u.id()), ActionAudit.INCIDENT_CLOTURE, incident, "A5 (RG-07, déclarant)");
        exiger(!incident.estResoluPar(u.id()), ActionAudit.INCIDENT_CLOTURE, incident, "A5 (RG-07, a résolu)");
        return true;
    }

    /** A1, A8 (RG-16) dans les deux sens, et A7 (RG-17) si un nouvel analyste est donné. */
    public boolean peutReclasser(UtilisateurConnecte u, UUID incidentId, NiveauClassification niveau, UUID analysteId) {
        Incident incident = chargerHabilite(u, incidentId, ActionAudit.INCIDENT_RECLASSE);
        exigerDroitSecret(u, niveau, ActionAudit.INCIDENT_RECLASSE, incident);
        exigerDroitSecret(u, incident.getClassification(), ActionAudit.INCIDENT_RECLASSE, incident);
        if (analysteId != null) {
            exigerAnalysteHabilite(analysteId, niveau, ActionAudit.INCIDENT_RECLASSE, incident);
        }
        return true;
    }

    /** A1 et A2 : le déclarant peut toujours écrire sur son incident. */
    public boolean peutCommenter(UtilisateurConnecte u, UUID incidentId) {
        chargerLisible(u, incidentId, ActionAudit.COMMENTAIRE_AJOUTE);
        return true;
    }

    // --- Demandes de modification ---

    /** A2 (RG-10, RG-11) : seulement sur l'incident qu'on a déclaré. */
    public boolean peutDemander(UtilisateurConnecte u, UUID incidentId) {
        Incident incident = chargerLisible(u, incidentId, ActionAudit.MODIFICATION_DEMANDEE);
        exiger(incident.estDeclarePar(u.id()), ActionAudit.MODIFICATION_DEMANDEE, incident, "A2 (RG-11)");
        return true;
    }

    /**
     * A1, A3 et A5 (RG-12) : l'analyste assigné décide s'il est apte (compte actif, toujours analyste, habilitation
     * qui couvre la classification) et s'il n'est pas le demandeur ; sinon, un Responsable décide. Le demandeur ne
     * décide jamais.
     */
    public boolean peutDecider(UtilisateurConnecte u, UUID incidentId, UUID demandeId) {
        ActionAudit action = ActionAudit.MODIFICATION_ACCEPTEE;
        Incident incident = chargerHabilite(u, incidentId, action);
        DemandeModification demande = demandes.findByIdAndIncidentId(demandeId, incidentId)
                .orElseThrow(() -> new IntrouvableException("Cette demande n'existe pas."));
        exiger(!demande.estDemandeePar(u.id()), action, incident, "A5 (RG-12)");
        Utilisateur analyste = incident.getAnalyste();
        boolean analystePeutDecider = analyste != null && !demande.estDemandeePar(analyste.getId())
                && estAnalysteApte(analyste, incident.getClassification());
        exiger(analystePeutDecider ? incident.estAssigneA(u.id()) : estResponsable(u), action, incident,
                "A3 (RG-12)");
        return true;
    }

    // --- Comptes ---

    /** A5 (RG-08) : un Administrateur ne change ni son rôle, ni son habilitation, et ne se désactive pas. */
    public boolean peutModifierCompte(UtilisateurConnecte u, UUID compteId, ModificationCompteRequete demande) {
        boolean changeSesDroits = demande.role() != null && !demande.role().equals(u.role())
                || demande.habilitation() != null && demande.habilitation() != u.habilitation()
                || Boolean.FALSE.equals(demande.actif());
        if (u.id().equals(compteId) && changeSesDroits) {
            throw new AccesRefuseException(ActionAudit.COMPTE_MODIFIE, "compte " + u.identifiant(), "A5 (RG-08)", true);
        }
        return true;
    }

    /** A5 (BF-28) : un Administrateur ne réinitialise jamais son propre compte. */
    public boolean peutReinitialiserCompte(UtilisateurConnecte u, UUID compteId) {
        if (u.id().equals(compteId)) {
            throw new AccesRefuseException(ActionAudit.COMPTE_REINITIALISE, "compte " + u.identifiant(), "A5 (BF-28)",
                    true);
        }
        return true;
    }

    // --- Briques communes ---

    /**
     * A2 : le déclarant lit toujours son incident. A1 : un membre du SOC lit selon son habilitation. Un incident
     * illisible et un incident inconnu donnent la même réponse.
     */
    private Incident chargerLisible(UtilisateurConnecte u, UUID incidentId, ActionAudit action) {
        Incident incident = incidents.findById(incidentId).orElseThrow(() ->
                new AccesRefuseException(action, "incident inconnu " + incidentId, "incident inconnu", false));
        if (incident.estDeclarePar(u.id()) || estSoc(u) && voitAnalyse(u, incident)) {
            return incident;
        }
        throw new AccesRefuseException(action, incident.getReference(), estSoc(u) ? "A1 (RG-04)" : "A2 (RG-05)", false);
    }

    /** A1 sans exception, pour toute action du SOC : même sur son propre incident, l'habilitation est exigée. */
    private Incident chargerHabilite(UtilisateurConnecte u, UUID incidentId, ActionAudit action) {
        Incident incident = chargerLisible(u, incidentId, action);
        exiger(voitAnalyse(u, incident), action, incident, "A1 (RG-04)");
        return incident;
    }

    private boolean estAnalysteAssigne(UtilisateurConnecte u, UUID incidentId, ActionAudit action) {
        Incident incident = chargerHabilite(u, incidentId, action);
        exiger(incident.estAssigneA(u.id()), action, incident, "A3 (RG-06)");
        return true;
    }

    /** Le compte est verrouillé jusqu'à la fin : son rôle ne peut pas changer pendant l'affectation (RG-19). */
    private void exigerAnalysteHabilite(UUID analysteId, NiveauClassification niveau, ActionAudit action,
                                        Incident incident) {
        boolean habilite = utilisateurs.chercherEtVerrouiller(analysteId)
                .filter(a -> estAnalysteApte(a, niveau))
                .isPresent();
        exiger(habilite, action, incident, "A7 (RG-17)");
    }

    /** Un analyste peut traiter un incident de ce niveau : compte actif, rôle qui résout, habilitation qui couvre. */
    private static boolean estAnalysteApte(Utilisateur analyste, NiveauClassification niveau) {
        return analyste.isActif() && analyste.getRole().possede("INCIDENT_RESOLVE")
                && analyste.getHabilitation() != null && analyste.getHabilitation().couvre(niveau);
    }

    private static void exigerDroitSecret(UtilisateurConnecte u, NiveauClassification niveau, ActionAudit action,
                                          Incident incident) {
        exiger(niveau != NiveauClassification.SECRET || u.peut("INCIDENT_CLASSIFY_SECRET"), action, incident,
                "A8 (RG-16)");
    }

    private static void exiger(boolean condition, ActionAudit action, Incident incident, String regle) {
        if (!condition) {
            throw new AccesRefuseException(action, incident.getReference(), regle, true);
        }
    }

    /** Celui qui assigne les incidents répond quand aucun analyste ne peut décider. */
    private static boolean estResponsable(UtilisateurConnecte u) {
        return u.peut("INCIDENT_ASSIGN");
    }

    /** Membre du SOC : la permission de qualifier distingue l'Analyste et le Responsable du simple Déclarant. */
    private static boolean estSoc(UtilisateurConnecte u) {
        return u.peut("INCIDENT_QUALIFY");
    }
}
