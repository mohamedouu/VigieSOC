package ma.vigiesoc.qualification;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface PropositionQualificationRepository extends JpaRepository<PropositionQualification, UUID> {

    /** Une seule proposition par incident : elle est recalculée tant qu'elle n'est pas décidée. */
    Optional<PropositionQualification> findByIncidentId(UUID incidentId);
}
