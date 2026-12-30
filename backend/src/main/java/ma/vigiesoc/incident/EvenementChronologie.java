package ma.vigiesoc.incident;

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
import ma.vigiesoc.utilisateur.Utilisateur;

/** Une ligne de la chronologie (BF-16). La description n'est pas chiffrée : elle ne recopie aucun texte saisi. */
@Entity
public class EvenementChronologie {

    @Id
    @GeneratedValue
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    @ManyToOne(fetch = FetchType.LAZY)
    private Utilisateur auteur;
    @Enumerated(EnumType.STRING)
    private TypeEvenement type;
    private String description;
    @Convert(converter = ChampChiffre.class)
    private String valeurAvant;
    @Convert(converter = ChampChiffre.class)
    private String valeurApres;
    private Instant date;

    protected EvenementChronologie() {
    }

    EvenementChronologie(Incident incident, Utilisateur auteur, TypeEvenement type, String description,
                         String valeurAvant, String valeurApres, Instant date) {
        this.incident = incident;
        this.auteur = auteur;
        this.type = type;
        this.description = description;
        this.valeurAvant = valeurAvant;
        this.valeurApres = valeurApres;
        this.date = date;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public TypeEvenement getType() {
        return type;
    }

    public String getDescription() {
        return description;
    }

    public String getValeurAvant() {
        return valeurAvant;
    }

    public String getValeurApres() {
        return valeurApres;
    }

    public Instant getDate() {
        return date;
    }
}
