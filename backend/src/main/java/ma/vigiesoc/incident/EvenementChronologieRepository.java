package ma.vigiesoc.incident;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvenementChronologieRepository extends JpaRepository<EvenementChronologie, UUID> {

    @EntityGraph(attributePaths = "auteur")
    List<EvenementChronologie> findByIncidentIdOrderByDate(UUID incidentId);
}
