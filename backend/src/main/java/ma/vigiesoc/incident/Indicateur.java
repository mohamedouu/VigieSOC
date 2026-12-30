package ma.vigiesoc.incident;

import java.util.UUID;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import ma.vigiesoc.commun.ChampChiffre;

/** Trace technique relevée par l'analyste : adresse IP, compte, serveur… */
@Entity
public class Indicateur {

    @Id
    @GeneratedValue
    private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    private String type;
    @Convert(converter = ChampChiffre.class)
    private String valeur;

    protected Indicateur() {
    }

    Indicateur(Incident incident, String type, String valeur) {
        this.incident = incident;
        this.type = type;
        this.valeur = valeur;
    }

    public String getType() {
        return type;
    }

    public String getValeur() {
        return valeur;
    }
}
