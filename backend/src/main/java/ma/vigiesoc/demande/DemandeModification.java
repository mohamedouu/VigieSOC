package ma.vigiesoc.demande;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import ma.vigiesoc.commun.ChampChiffre;
import ma.vigiesoc.commun.ConflitException;
import ma.vigiesoc.incident.ChampModifiable;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.utilisateur.Utilisateur;

/** RG-10 : le déclarant ne modifie jamais son incident, il le demande et le SOC décide. */
@Entity
public class DemandeModification {

    @Id
    @GeneratedValue
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Utilisateur demandeur;
    @Enumerated(EnumType.STRING)
    private ChampModifiable champ;
    @Convert(converter = ChampChiffre.class)
    private String ancienneValeur;
    @Convert(converter = ChampChiffre.class)
    private String nouvelleValeur;
    @Convert(converter = ChampChiffre.class)
    private String justification;
    @Enumerated(EnumType.STRING)
    private StatutDemande statut;
    @Convert(converter = ChampChiffre.class)
    private String motifRefus;
    private Instant dateDemande;
    private Instant dateDecision;
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur decideur;

    protected DemandeModification() {
    }

    DemandeModification(Incident incident, Utilisateur demandeur, ChampModifiable champ, String nouvelleValeur,
                        String justification, Instant maintenant) {
        this.incident = incident;
        this.demandeur = demandeur;
        this.champ = champ;
        this.ancienneValeur = champ.lireDans(incident);
        this.nouvelleValeur = nouvelleValeur;
        this.justification = justification;
        this.statut = StatutDemande.EN_ATTENTE;
        this.dateDemande = maintenant;
    }

    void accepter(Utilisateur auteur, Instant maintenant) {
        decider(StatutDemande.ACCEPTEE, auteur, maintenant);
    }

    void refuser(String motif, Utilisateur auteur, Instant maintenant) {
        decider(StatutDemande.REFUSEE, auteur, maintenant);
        motifRefus = motif;
    }

    private void decider(StatutDemande decision, Utilisateur auteur, Instant maintenant) {
        if (statut != StatutDemande.EN_ATTENTE) {
            throw new ConflitException("Cette demande a déjà reçu une réponse.");
        }
        statut = decision;
        decideur = auteur;
        dateDecision = maintenant;
    }

    public boolean estDemandeePar(UUID utilisateurId) {
        return demandeur.getId().equals(utilisateurId);
    }

    UUID getId() {
        return id;
    }

    ChampModifiable getChamp() {
        return champ;
    }

    String getAncienneValeur() {
        return ancienneValeur;
    }

    String getNouvelleValeur() {
        return nouvelleValeur;
    }

    String getJustification() {
        return justification;
    }

    StatutDemande getStatut() {
        return statut;
    }

    String getMotifRefus() {
        return motifRefus;
    }

    Instant getDateDemande() {
        return dateDemande;
    }

    Instant getDateDecision() {
        return dateDecision;
    }

    Utilisateur getDemandeur() {
        return demandeur;
    }

    Utilisateur getDecideur() {
        return decideur;
    }
}
