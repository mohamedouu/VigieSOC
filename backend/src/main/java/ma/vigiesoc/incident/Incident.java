package ma.vigiesoc.incident;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import ma.vigiesoc.commun.ChampChiffre;
import ma.vigiesoc.commun.ConflitException;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.utilisateur.Utilisateur;

/**
 * Un incident et son cycle de vie. Chaque transition est une méthode qui vérifie sa garde de statut (règle A4),
 * comme les événements du modèle Event-B. Le statut ne change jamais autrement.
 */
@Entity
public class Incident {

    @Id
    @GeneratedValue
    private UUID id;
    private String reference;

    // --- Ce que le déclarant a fourni ---
    private String titre;
    @Convert(converter = ChampChiffre.class)
    private String description;
    @Convert(converter = ChampChiffre.class)
    private String elementsTechniques;
    @Enumerated(EnumType.STRING)
    private CategorieEnisa natureDeclaree;
    private boolean fichiersChiffres;
    @Enumerated(EnumType.STRING)
    private ImpactFonctionnel impactFonctionnel;
    @Enumerated(EnumType.STRING)
    private ImpactInformation impactInformation;
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur declarant;
    @Enumerated(EnumType.STRING)
    private SourceIncident source;

    // --- Ce que le SOC ajoute ---
    @Enumerated(EnumType.STRING)
    private Recuperabilite recuperabilite;
    @Enumerated(EnumType.STRING)
    private CategorieEnisa categorie;
    @Enumerated(EnumType.STRING)
    private Gravite gravite;
    @Enumerated(EnumType.STRING)
    private NiveauClassification classification;
    @ManyToMany
    @JoinTable(name = "incident_technique", joinColumns = @JoinColumn(name = "incident_id"),
            inverseJoinColumns = @JoinColumn(name = "technique_identifiant"))
    private Set<TechniqueMitre> techniques = new HashSet<>();
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur analyste;
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur resoluPar;
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur cloturePar;
    @Convert(converter = ChampChiffre.class)
    private String compteRendu;
    @Convert(converter = ChampChiffre.class)
    private String motifRejet;
    private Instant escaladeLe;

    // --- Suivi ---
    @Enumerated(EnumType.STRING)
    private StatutIncident statut;
    private Instant dateDeclaration;
    private Instant dateResolution;
    private Instant dateCloture;
    private Instant derniereActivite;
    /** Verrou optimiste : de deux modifications simultanées, une seule réussit. */
    @Version
    private Long version;

    protected Incident() {
    }

    /** RG-09 : un incident non qualifié est Confidentiel. Gravité et catégorie restent vides. */
    public Incident(String reference, Utilisateur declarant, DeclarationRequete d, Instant maintenant) {
        this.reference = reference;
        this.declarant = declarant;
        this.source = SourceIncident.DECLARATION;
        this.titre = d.titre().strip();
        this.description = d.description();
        this.elementsTechniques = d.elementsTechniques();
        this.natureDeclaree = d.natureDeclaree();
        this.fichiersChiffres = Boolean.TRUE.equals(d.fichiersChiffres()); // réponse facultative
        this.impactFonctionnel = d.impactFonctionnel();
        this.impactInformation = d.impactInformation();
        this.classification = NiveauClassification.CONFIDENTIEL;
        this.statut = StatutIncident.NOUVEAU;
        this.dateDeclaration = maintenant;
        this.derniereActivite = maintenant;
    }

    // --- Transitions ---

    /** Question 4, avant la qualification : sert à recalculer la proposition (BF-27). */
    public void renseignerRecuperabilite(Recuperabilite reponse, Instant maintenant) {
        exigerStatut("recalculer la proposition", StatutIncident.NOUVEAU);
        recuperabilite = reponse;
        toucher(maintenant);
    }

    /** RG-15 : validation humaine de la qualification. */
    public void qualifier(CategorieEnisa categorieValidee, Gravite graviteValidee, NiveauClassification niveau,
                          Set<TechniqueMitre> techniquesValidees, Instant maintenant) {
        exigerStatut("qualifier", StatutIncident.NOUVEAU);
        categorie = categorieValidee;
        gravite = graviteValidee;
        classification = niveau;
        techniques.addAll(techniquesValidees);
        passerA(StatutIncident.QUALIFIE, maintenant);
    }

    public void assigner(Utilisateur nouvelAnalyste, Instant maintenant) {
        exigerStatut("assigner", StatutIncident.QUALIFIE);
        analyste = nouvelAnalyste;
        passerA(StatutIncident.ASSIGNE, maintenant);
    }

    /** RG-02 : l'incident garde son statut et passe directement d'un analyste à l'autre. */
    public void reassigner(Utilisateur nouvelAnalyste, Instant maintenant) {
        exigerStatut("réassigner", StatutIncident.ASSIGNE, StatutIncident.EN_COURS);
        if (nouvelAnalyste.getId().equals(analyste.getId())) {
            throw new ConflitException("L'incident est déjà assigné à cet analyste.");
        }
        analyste = nouvelAnalyste;
        toucher(maintenant);
    }

    public void demarrer(Instant maintenant) {
        exigerStatut("démarrer", StatutIncident.ASSIGNE);
        passerA(StatutIncident.EN_COURS, maintenant);
    }

    public void escalader(Instant maintenant) {
        exigerStatut("escalader", StatutIncident.EN_COURS);
        escaladeLe = maintenant;
        toucher(maintenant);
    }

    public void resoudre(Utilisateur auteur, String texte, Instant maintenant) {
        exigerStatut("résoudre", StatutIncident.EN_COURS);
        resoluPar = auteur;
        compteRendu = texte;
        dateResolution = maintenant;
        passerA(StatutIncident.RESOLU, maintenant);
    }

    public void rejeter(String motif, boolean demandeEnAttente, Instant maintenant) {
        exigerStatut("rejeter", StatutIncident.QUALIFIE);
        exigerAucuneDemande(demandeEnAttente);
        motifRejet = motif;
        passerA(StatutIncident.REJETE, maintenant);
    }

    public void cloturer(Utilisateur auteur, boolean demandeEnAttente, Instant maintenant) {
        exigerStatut("clôturer", StatutIncident.RESOLU);
        exigerAucuneDemande(demandeEnAttente);
        cloturePar = auteur;
        dateCloture = maintenant;
        passerA(StatutIncident.CLOTURE, maintenant);
    }

    /**
     * RG-17 : si le nouveau niveau dépasse l'habilitation de l'analyste, un autre analyste est donné en même temps.
     * L'habilitation du nouvel analyste est vérifiée par la règle A7.
     */
    public void reclasser(NiveauClassification niveau, Utilisateur nouvelAnalyste, Instant maintenant) {
        exigerStatut("reclasser", StatutIncident.QUALIFIE, StatutIncident.ASSIGNE, StatutIncident.EN_COURS,
                StatutIncident.RESOLU);
        if (niveau == classification) {
            throw new ConflitException("L'incident a déjà cette classification.");
        }
        if (nouvelAnalyste != null) {
            reassigner(nouvelAnalyste, maintenant);
        } else if (analyste != null && !analyste.getHabilitation().couvre(niveau)) {
            throw new ConflitException("L'habilitation de l'analyste assigné est insuffisante pour ce niveau : "
                    + "choisissez un autre analyste en même temps.");
        }
        classification = niveau;
        toucher(maintenant);
    }

    /** RG-10, RG-14 : applique une demande acceptée. La valeur a été vérifiée à la création de la demande. */
    public void corriger(ChampModifiable champ, String valeur, Instant maintenant) {
        noterActivite(maintenant);
        switch (champ) {
            case TITRE -> titre = valeur;
            case DESCRIPTION -> description = valeur;
            case NATURE_DECLAREE -> natureDeclaree = CategorieEnisa.valueOf(valeur);
            case ELEMENTS_TECHNIQUES -> elementsTechniques = valeur;
            case IMPACT_FONCTIONNEL -> impactFonctionnel = ImpactFonctionnel.valueOf(valeur);
            case IMPACT_INFORMATION -> impactInformation = ImpactInformation.valueOf(valeur);
        }
    }

    /** Toute autre modification (commentaire, indicateur, demande) : refusée sur un incident terminé (RG-03). */
    public void noterActivite(Instant maintenant) {
        if (StatutIncident.TERMINES.contains(statut)) {
            throw new ConflitException("L'incident est « " + statut.getLibelle() + " » : il n'est plus modifiable.");
        }
        toucher(maintenant);
    }

    private void exigerStatut(String action, StatutIncident... permis) {
        if (!Arrays.asList(permis).contains(statut)) {
            throw new ConflitException("Impossible de " + action + " : l'incident est « " + statut.getLibelle() + " ».");
        }
    }

    /** RG-18 : le déclarant reçoit toujours une réponse. */
    private static void exigerAucuneDemande(boolean demandeEnAttente) {
        if (demandeEnAttente) {
            throw new ConflitException("Une demande de modification est en attente : il faut d'abord y répondre.");
        }
    }

    private void passerA(StatutIncident nouveau, Instant maintenant) {
        statut = nouveau;
        toucher(maintenant);
    }

    private void toucher(Instant maintenant) {
        derniereActivite = maintenant;
    }

    // --- Lecture ---

    public boolean estDeclarePar(UUID utilisateurId) {
        return declarant != null && declarant.getId().equals(utilisateurId);
    }

    public boolean estAssigneA(UUID utilisateurId) {
        return analyste != null && analyste.getId().equals(utilisateurId);
    }

    public boolean estResoluPar(UUID utilisateurId) {
        return resoluPar != null && resoluPar.getId().equals(utilisateurId);
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public String getTitre() {
        return titre;
    }

    public String getDescription() {
        return description;
    }

    public String getElementsTechniques() {
        return elementsTechniques;
    }

    public CategorieEnisa getNatureDeclaree() {
        return natureDeclaree;
    }

    public boolean isFichiersChiffres() {
        return fichiersChiffres;
    }

    public ImpactFonctionnel getImpactFonctionnel() {
        return impactFonctionnel;
    }

    public ImpactInformation getImpactInformation() {
        return impactInformation;
    }

    public Utilisateur getDeclarant() {
        return declarant;
    }

    public SourceIncident getSource() {
        return source;
    }

    public Recuperabilite getRecuperabilite() {
        return recuperabilite;
    }

    public CategorieEnisa getCategorie() {
        return categorie;
    }

    public Gravite getGravite() {
        return gravite;
    }

    public NiveauClassification getClassification() {
        return classification;
    }

    public Set<TechniqueMitre> getTechniques() {
        return techniques;
    }

    public Utilisateur getAnalyste() {
        return analyste;
    }

    public Utilisateur getResoluPar() {
        return resoluPar;
    }

    public Utilisateur getCloturePar() {
        return cloturePar;
    }

    public String getCompteRendu() {
        return compteRendu;
    }

    public String getMotifRejet() {
        return motifRejet;
    }

    public Instant getEscaladeLe() {
        return escaladeLe;
    }

    public StatutIncident getStatut() {
        return statut;
    }

    public Instant getDateDeclaration() {
        return dateDeclaration;
    }

    public Instant getDateResolution() {
        return dateResolution;
    }

    public Instant getDateCloture() {
        return dateCloture;
    }

    public Instant getDerniereActivite() {
        return derniereActivite;
    }
}
