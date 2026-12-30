package ma.vigiesoc.utilisateur;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import ma.vigiesoc.commun.NiveauClassification;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, UUID> {

    Optional<Utilisateur> findByIdentifiant(String identifiant);

    boolean existsByIdentifiant(String identifiant);

    /** Droits à jour de l'utilisateur, lus à chaque requête. */
    @Query("""
            SELECT u FROM Utilisateur u JOIN FETCH u.role r LEFT JOIN FETCH r.permissions
             WHERE u.id = :id AND u.actif = true
            """)
    Optional<Utilisateur> chercherActifAvecDroits(UUID id);

    /**
     * Verrouille la ligne du compte jusqu'à la fin de la transaction : les essais de connexion simultanés sont tous
     * comptés, et un compte ne change pas de rôle pendant qu'on lui assigne un incident.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Utilisateur u WHERE u.id = :id")
    Optional<Utilisateur> chercherEtVerrouiller(UUID id);

    /** Toujours dans le même ordre : deux administrateurs qui agissent en même temps ne se bloquent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM Utilisateur u WHERE u.role.code = 'ADMINISTRATEUR' AND u.actif = true ORDER BY u.id")
    List<Utilisateur> verrouillerAdministrateursActifs();

    @Query("""
            SELECT u FROM Utilisateur u JOIN u.role.permissions p
             WHERE u.actif = true AND p.code = :permission AND u.habilitation IN :niveaux
             ORDER BY u.nomComplet
            """)
    List<Utilisateur> chercherActifsAvecPermission(String permission, Collection<NiveauClassification> niveaux);

    long countByActif(boolean actif);

    long countByActifTrueAndVerrouilleJusquaAfter(Instant maintenant);

    @EntityGraph(attributePaths = "role")
    Page<Utilisateur> findAllBy(Pageable page);
}
