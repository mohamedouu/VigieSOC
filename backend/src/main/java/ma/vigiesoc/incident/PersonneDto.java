package ma.vigiesoc.incident;

import java.util.UUID;

import ma.vigiesoc.utilisateur.Utilisateur;

public record PersonneDto(UUID id, String nomComplet) {

    public static PersonneDto de(Utilisateur u) {
        return u == null ? null : new PersonneDto(u.getId(), u.getNomComplet());
    }
}
