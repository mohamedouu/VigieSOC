package ma.vigiesoc.demande;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.vigiesoc.acces.IncidentAccessPolicy;
import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.commun.ConflitException;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.incident.ChampModifiable;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.incident.SuiviIncident;
import ma.vigiesoc.incident.TypeEvenement;
import ma.vigiesoc.qualification.CalculProposition;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** Demandes de modification (BF-23 à BF-25, RG-10 à RG-14). */
@Service
public class DemandeService {

    private final DemandeModificationRepository demandes;
    private final IncidentRepository incidents;
    private final UtilisateurRepository utilisateurs;
    private final IncidentAccessPolicy politique;
    private final CalculProposition calcul;
    private final SuiviIncident suivi;
    private final Clock horloge;

    DemandeService(DemandeModificationRepository demandes, IncidentRepository incidents,
                   UtilisateurRepository utilisateurs, IncidentAccessPolicy politique, CalculProposition calcul,
                   SuiviIncident suivi, Clock horloge) {
        this.demandes = demandes;
        this.incidents = incidents;
        this.utilisateurs = utilisateurs;
        this.politique = politique;
        this.calcul = calcul;
        this.suivi = suivi;
        this.horloge = horloge;
    }

    /** RG-11 (déclarant seulement) est vérifiée par la règle A2. */
    @PreAuthorize("hasAuthority('MODIFICATION_REQUEST') and @incidentAccessPolicy.peutDemander(principal, #id)")
    @Transactional
    public void demander(UUID id, ChampModifiable champ, String nouvelleValeur, String justification) {
        Incident incident = charger(id);
        incident.noterActivite(horloge.instant()); // RG-13 : refusé sur un incident terminé
        if (demandes.existsByIncidentIdAndStatut(id, StatutDemande.EN_ATTENTE)) {
            throw new ConflitException("Une demande est déjà en attente pour cet incident.");
        }
        String valeur = nouvelleValeur.strip();
        champ.verifier(valeur);
        if (valeur.equals(champ.lireDans(incident))) {
            throw new DonneeInvalideException("La nouvelle valeur est identique à la valeur actuelle.");
        }
        demandes.save(new DemandeModification(incident, moi(), champ, valeur, justification.strip(),
                horloge.instant()));
        suivi.noter(incident, TypeEvenement.DEMANDE, "a demandé une modification " + champ.getComplement(),
                ActionAudit.MODIFICATION_DEMANDEE, detail(champ, champ.lireDans(incident), valeur));
    }

    @PreAuthorize("hasAuthority('INCIDENT_READ') and @incidentAccessPolicy.peutLire(principal, #id)")
    @Transactional(readOnly = true)
    public List<DemandeDto> lister(UUID id) {
        boolean voitAnalyse = politique.voitAnalyse(UtilisateurConnecte.actuel(), charger(id));
        return demandes.findByIncidentIdOrderByDateDemandeDesc(id).stream()
                .map(d -> DemandeDto.de(d, voitAnalyse)).toList();
    }

    /** RG-14 : l'ancienne valeur reste dans la chronologie. */
    @PreAuthorize("hasAuthority('MODIFICATION_DECIDE') "
            + "and @incidentAccessPolicy.peutDecider(principal, #id, #demandeId)")
    @Transactional
    public void accepter(UUID id, UUID demandeId) {
        Incident incident = charger(id);
        DemandeModification demande = chargerDemande(id, demandeId);
        demande.accepter(moi(), horloge.instant());

        ChampModifiable champ = demande.getChamp();
        String avant = champ.lireDans(incident);
        incident.corriger(champ, demande.getNouvelleValeur(), horloge.instant());
        if (champ.estUneReponse()) {
            reevaluer(incident);
        }
        suivi.noter(incident, TypeEvenement.DEMANDE_ACCEPTEE, "a accepté la modification " + champ.getComplement(),
                avant, demande.getNouvelleValeur(), ActionAudit.MODIFICATION_ACCEPTEE,
                detail(champ, avant, demande.getNouvelleValeur()));
    }

    /**
     * BF-27 : la proposition est recalculée tant que l'incident est « Nouveau ». Ensuite, les valeurs validées par une
     * personne ne changent pas : la chronologie signale seulement qu'elles sont à revoir.
     */
    private void reevaluer(Incident incident) {
        if (incident.getStatut() == StatutIncident.NOUVEAU) {
            calcul.calculer(incident);
            suivi.ajouterEvenement(incident, TypeEvenement.PROPOSITION_RECALCULEE,
                    "La proposition de qualification a été recalculée");
        } else {
            suivi.ajouterEvenement(incident, TypeEvenement.A_REEVALUER,
                    "Une réponse du déclarant a changé après la qualification : gravité et classification à réévaluer");
        }
    }

    @PreAuthorize("hasAuthority('MODIFICATION_DECIDE') "
            + "and @incidentAccessPolicy.peutDecider(principal, #id, #demandeId)")
    @Transactional
    public void refuser(UUID id, UUID demandeId, String motif) {
        Incident incident = charger(id);
        DemandeModification demande = chargerDemande(id, demandeId);
        demande.refuser(motif.strip(), moi(), horloge.instant());
        incident.noterActivite(horloge.instant());
        suivi.noter(incident, TypeEvenement.DEMANDE_REFUSEE,
                "a refusé la modification " + demande.getChamp().getComplement(), ActionAudit.MODIFICATION_REFUSEE,
                demande.getChamp().name());
    }

    /** ES-20 : valeurs avant et après pour une réponse à choix ; un texte libre n'est jamais recopié dans l'audit. */
    private static String detail(ChampModifiable champ, String avant, String apres) {
        return champ.estUneReponse() ? champ + " : " + avant + " -> " + apres : champ.name();
    }

    private Incident charger(UUID id) {
        return incidents.findById(id).orElseThrow();
    }

    private DemandeModification chargerDemande(UUID id, UUID demandeId) {
        return demandes.findByIdAndIncidentId(demandeId, id).orElseThrow();
    }

    private Utilisateur moi() {
        return utilisateurs.getReferenceById(UtilisateurConnecte.actuel().id());
    }
}
