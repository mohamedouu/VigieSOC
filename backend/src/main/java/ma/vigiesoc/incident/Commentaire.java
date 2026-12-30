package ma.vigiesoc.incident;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import ma.vigiesoc.commun.ChampChiffre;
import ma.vigiesoc.utilisateur.Utilisateur;

@Entity
public class Commentaire {

    @Id
    @GeneratedValue
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Utilisateur auteur;
    @Convert(converter = ChampChiffre.class)
    private String contenu;
    private Instant dateCreation;

    protected Commentaire() {
    }

    Commentaire(Incident incident, Utilisateur auteur, String contenu, Instant maintenant) {
        this.incident = incident;
        this.auteur = auteur;
        this.contenu = contenu;
        this.dateCreation = maintenant;
    }

    public UUID getId() {
        return id;
    }

    public Utilisateur getAuteur() {
        return auteur;
    }

    public String getContenu() {
        return contenu;
    }

    public Instant getDateCreation() {
        return dateCreation;
    }
}
