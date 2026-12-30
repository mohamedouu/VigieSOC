package ma.vigiesoc.qualification;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import ma.vigiesoc.commun.ChampChiffre;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.TechniqueMitre;
import ma.vigiesoc.utilisateur.Utilisateur;

/** Aide au tri : une proposition reste une proposition tant qu'une personne ne l'a pas validée (RG-15). */
@Entity
public class PropositionQualification {

    @Id
    @GeneratedValue
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    @Enumerated(EnumType.STRING)
    private CategorieEnisa categorie;
    @Enumerated(EnumType.STRING)
    private Gravite gravite;
    @Enumerated(EnumType.STRING)
    private NiveauClassification classification;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technique_identifiant")
    private TechniqueMitre technique;
    /** Codes des règles, séparés par des virgules : « G5,C1 ». */
    private String reglesAppliquees;
    @Enumerated(EnumType.STRING)
    private StatutProposition statut;
    @Convert(converter = ChampChiffre.class)
    private String justificationCorrection;
    private Instant dateCalcul;
    private Instant dateDecision;
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur validePar;

    protected PropositionQualification() {
    }

    PropositionQualification(Incident incident) {
        this.incident = incident;
        this.statut = StatutProposition.PROPOSEE;
    }

    void remplir(MoteurQualification.Resultat resultat, TechniqueMitre techniqueProposee, Instant maintenant) {
        categorie = resultat.categorie();
        gravite = resultat.gravite();
        classification = resultat.classification();
        technique = techniqueProposee;
        reglesAppliquees = String.join(",", resultat.regles());
        dateCalcul = maintenant;
    }

    /** Ajouter une technique n'est pas une correction ; retirer celle qui était proposée en est une. */
    boolean estCorrigeePar(CategorieEnisa autreCategorie, Gravite autreGravite, NiveauClassification autreNiveau,
                           Set<TechniqueMitre> techniques) {
        return categorie != autreCategorie || gravite != autreGravite || classification != autreNiveau
                || technique != null && techniques.stream()
                        .noneMatch(t -> t.getIdentifiant().equals(technique.getIdentifiant()));
    }

    void decider(StatutProposition decision, String justification, Utilisateur auteur, Instant maintenant) {
        statut = decision;
        justificationCorrection = justification;
        validePar = auteur;
        dateDecision = maintenant;
    }

    CategorieEnisa getCategorie() {
        return categorie;
    }

    Gravite getGravite() {
        return gravite;
    }

    NiveauClassification getClassification() {
        return classification;
    }

    TechniqueMitre getTechnique() {
        return technique;
    }

    List<String> getRegles() {
        return List.of(reglesAppliquees.split(","));
    }

    StatutProposition getStatut() {
        return statut;
    }

    String getJustificationCorrection() {
        return justificationCorrection;
    }

    Instant getDateCalcul() {
        return dateCalcul;
    }

    Instant getDateDecision() {
        return dateDecision;
    }

    Utilisateur getValidePar() {
        return validePar;
    }
}
