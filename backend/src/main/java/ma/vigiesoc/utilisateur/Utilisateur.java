package ma.vigiesoc.utilisateur;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import ma.vigiesoc.commun.ChampChiffre;
import ma.vigiesoc.commun.NiveauClassification;

@Entity
public class Utilisateur {

    /** ES-03 : 5 échecs, puis 15 minutes de verrouillage. */
    static final int ECHECS_MAX = 5;
    static final Duration DUREE_VERROUILLAGE = Duration.ofMinutes(15);

    @Id
    @GeneratedValue
    private UUID id;
    private String identifiant;
    private String nomComplet;
    private String email;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_code")
    private Role role;

    @Enumerated(EnumType.STRING)
    private NiveauClassification habilitation;
    private boolean actif = true;

    private String motDePasseHache;
    /** Vrai tant que la personne n'a pas choisi elle-même son mot de passe. */
    private boolean motDePasseTemporaire = true;

    private boolean mfaActive;
    @Convert(converter = ChampChiffre.class)
    private String secretTotp;
    /** Dernier intervalle de 30 s accepté : le même code ne sert jamais deux fois. */
    private Long dernierPasTotp;

    private int tentativesEchouees;
    private int echecsMfa;
    private Instant verrouilleJusqua;
    /** Instant de la dernière réinitialisation (BF-28) : toute session ouverte avant est fermée. */
    private Instant sessionsFermeesAvant;

    @Column(updatable = false)
    private Instant creeLe;
    @Version
    private Long version;

    protected Utilisateur() {
    }

    public Utilisateur(String identifiant, String nomComplet, String email, Role role,
                       NiveauClassification habilitation, String motDePasseHache, Instant maintenant) {
        this.identifiant = identifiant;
        this.nomComplet = nomComplet;
        this.email = email;
        this.role = role;
        this.habilitation = habilitation;
        this.motDePasseHache = motDePasseHache;
        this.creeLe = maintenant;
    }

    // --- Connexion ---

    public boolean estVerrouille(Instant maintenant) {
        return verrouilleJusqua != null && maintenant.isBefore(verrouilleJusqua);
    }

    /** Renvoie vrai si cet échec verrouille le compte. */
    public boolean noterEchecMotDePasse(Instant maintenant) {
        tentativesEchouees++;
        return verrouillerSi(tentativesEchouees >= ECHECS_MAX, maintenant);
    }

    /** Renvoie vrai si cet échec verrouille le compte. */
    public boolean noterEchecMfa(Instant maintenant) {
        echecsMfa++;
        return verrouillerSi(echecsMfa >= ECHECS_MAX, maintenant);
    }

    private boolean verrouillerSi(boolean trop, Instant maintenant) {
        if (trop) {
            verrouilleJusqua = maintenant.plus(DUREE_VERROUILLAGE);
            // Après le déverrouillage automatique, la personne a de nouveau 5 essais
            tentativesEchouees = 0;
            echecsMfa = 0;
        }
        return trop;
    }

    public void noterConnexionReussie(long pasTotp) {
        dernierPasTotp = pasTotp;
        tentativesEchouees = 0;
        echecsMfa = 0;
        verrouilleJusqua = null;
    }

    public void choisirMotDePasse(String nouveauHache) {
        motDePasseHache = nouveauHache;
        motDePasseTemporaire = false;
    }

    /**
     * Une session ouverte avant la dernière réinitialisation ne vaut plus rien. Une session complète sans instant de
     * connexion est fermée aussi dès que le compte a été réinitialisé une fois : refus par défaut.
     */
    public boolean sessionFermee(Instant connecteLe) {
        return sessionsFermeesAvant != null && (connecteLe == null || connecteLe.isBefore(sessionsFermeesAvant));
    }

    // --- Réinitialisation (BF-28) ---

    /** Mot de passe ou téléphone perdu : tout repart comme à la création du compte, et les sessions sont fermées. */
    public void reinitialiser(String motDePasseTemporaireHache, Instant maintenant) {
        motDePasseHache = motDePasseTemporaireHache;
        motDePasseTemporaire = true;
        mfaActive = false;
        secretTotp = null;
        dernierPasTotp = null;
        tentativesEchouees = 0;
        echecsMfa = 0;
        verrouilleJusqua = null;
        sessionsFermeesAvant = maintenant;
    }

    // --- MFA ---

    public void preparerMfa(String secret) {
        if (mfaActive) {
            throw new IllegalStateException("Un compte déjà enrôlé ne reçoit pas de nouveau secret");
        }
        secretTotp = secret;
    }

    public void activerMfa() {
        mfaActive = true;
    }

    // --- Gestion par l'Administrateur ---

    void modifierProfil(String nouveauNom, String nouvelEmail) {
        nomComplet = nouveauNom;
        email = nouvelEmail;
    }

    void changerRole(Role nouveau) {
        role = nouveau;
    }

    void changerHabilitation(NiveauClassification nouvelle) {
        habilitation = nouvelle;
    }

    void changerEtat(boolean nouvelEtat) {
        actif = nouvelEtat;
    }

    public UUID getId() {
        return id;
    }

    public String getIdentifiant() {
        return identifiant;
    }

    public String getNomComplet() {
        return nomComplet;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    public NiveauClassification getHabilitation() {
        return habilitation;
    }

    public boolean isActif() {
        return actif;
    }

    public String getMotDePasseHache() {
        return motDePasseHache;
    }

    public boolean isMotDePasseTemporaire() {
        return motDePasseTemporaire;
    }

    public boolean isMfaActive() {
        return mfaActive;
    }

    public String getSecretTotp() {
        return secretTotp;
    }

    public Long getDernierPasTotp() {
        return dernierPasTotp;
    }

    public Instant getSessionsFermeesAvant() {
        return sessionsFermeesAvant;
    }
}
