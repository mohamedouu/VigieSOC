package ma.vigiesoc.utilisateur;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Permission {

    @Id
    private String code;
    private String description;

    protected Permission() {
    }

    public String getCode() {
        return code;
    }
}
