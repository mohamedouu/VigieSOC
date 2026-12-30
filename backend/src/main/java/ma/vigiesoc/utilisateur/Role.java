package ma.vigiesoc.utilisateur;

import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;

/** Un rôle est un ensemble de permissions. Le code vérifie les permissions, jamais le nom du rôle. */
@Entity
public class Role {

    @Id
    private String code;
    private String libelle;

    @ManyToMany
    @JoinTable(name = "role_permission", joinColumns = @JoinColumn(name = "role_code"),
            inverseJoinColumns = @JoinColumn(name = "permission_code"))
    private Set<Permission> permissions;

    protected Role() {
    }

    public String getCode() {
        return code;
    }

    public String getLibelle() {
        return libelle;
    }

    public Set<String> getCodesPermissions() {
        return permissions.stream().map(Permission::getCode).collect(Collectors.toUnmodifiableSet());
    }

    public boolean possede(String permission) {
        return getCodesPermissions().contains(permission);
    }
}
