package ma.vigiesoc.demande;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DemandeModificationRepository extends JpaRepository<DemandeModification, UUID> {

    boolean existsByIncidentIdAndStatut(UUID incidentId, StatutDemande statut);

    Optional<DemandeModification> findByIdAndIncidentId(UUID id, UUID incidentId);

    List<DemandeModification> findByIncidentIdOrderByDateDemandeDesc(UUID incidentId);
}
