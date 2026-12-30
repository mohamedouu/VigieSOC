package ma.vigiesoc.incident;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

interface CommentaireRepository extends JpaRepository<Commentaire, UUID> {

    @EntityGraph(attributePaths = "auteur")
    List<Commentaire> findByIncidentIdOrderByDateCreation(UUID incidentId);
}
