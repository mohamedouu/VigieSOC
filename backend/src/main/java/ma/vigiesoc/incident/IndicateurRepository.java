package ma.vigiesoc.incident;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface IndicateurRepository extends JpaRepository<Indicateur, UUID> {

    List<Indicateur> findByIncidentIdOrderByType(UUID incidentId);
}
