package ma.vigiesoc.incident;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Technique MITRE ATT&CK ; liste fixe remplie par la migration. */
@Entity
public class TechniqueMitre {

    @Id
    private String identifiant;
    private String nom;

    protected TechniqueMitre() {
    }

    public String getIdentifiant() {
        return identifiant;
    }

    public String getNom() {
        return nom;
    }
}
