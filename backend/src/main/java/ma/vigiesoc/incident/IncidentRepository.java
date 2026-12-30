package ma.vigiesoc.incident;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import ma.vigiesoc.commun.NiveauClassification;

public interface IncidentRepository extends JpaRepository<Incident, UUID>, JpaSpecificationExecutor<Incident> {

    @Query(value = "SELECT nextval('app.numero_incident')", nativeQuery = true)
    long prochainNumero();

    @Override
    @EntityGraph(attributePaths = "analyste")
    Page<Incident> findAll(Specification<Incident> criteres, Pageable page);

    /** Charge de travail d'un analyste, limitée aux incidents que le demandeur peut lire. */
    interface ChargeAnalyste {
        UUID getAnalysteId();

        long getNombre();
    }

    @Query("""
            SELECT i.analyste.id AS analysteId, count(i) AS nombre FROM Incident i
             WHERE i.statut IN :statuts AND i.classification IN :niveaux
             GROUP BY i.analyste.id
            """)
    List<ChargeAnalyste> compterParAnalyste(Collection<StatutIncident> statuts,
                                            Collection<NiveauClassification> niveaux);

    long countByAnalysteIdAndStatutIn(UUID analysteId, Collection<StatutIncident> statuts);

    long countByAnalysteIdAndStatutInAndClassificationNotIn(UUID analysteId, Collection<StatutIncident> statuts,
                                                            Collection<NiveauClassification> niveaux);
}
