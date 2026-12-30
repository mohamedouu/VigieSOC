package ma.vigiesoc.incident;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.NiveauClassification;

/** Critères de la liste, lus dans l'adresse. Un critère absent n'est pas appliqué. */
public record FiltreIncident(StatutIncident statut, Gravite gravite, NiveauClassification classification,
                             CategorieEnisa categorie, Boolean assigneAMoi, Boolean nonAssigne, Boolean declareParMoi,
                             @Size(max = 100) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String recherche,
                             Tri tri, Boolean croissant) {

    public enum Tri {
        DERNIERE_ACTIVITE, DATE_DECLARATION, REFERENCE, GRAVITE
    }

    /**
     * « analyseLisible » (règle A1) s'ajoute dès qu'un critère porte sur l'analyse du SOC. Sans cela, un déclarant
     * pourrait deviner la gravité de son incident Secret en essayant les filtres un par un, ou grâce au tri.
     */
    Specification<Incident> criteres(UUID moi, Specification<Incident> analyseLisible) {
        return (incident, requete, cb) -> {
            Predicate lisible = analyseLisible.toPredicate(incident, requete, cb);
            List<Predicate> tous = new ArrayList<>();
            if (statut != null) {
                tous.add(cb.equal(incident.get("statut"), statut));
            }
            if (gravite != null) {
                tous.add(cb.and(lisible, cb.equal(incident.get("gravite"), gravite)));
            }
            if (classification != null) {
                tous.add(cb.and(lisible, cb.equal(incident.get("classification"), classification)));
            }
            if (categorie != null) {
                tous.add(cb.and(lisible, cb.equal(incident.get("categorie"), categorie)));
            }
            if (Boolean.TRUE.equals(assigneAMoi)) {
                tous.add(cb.and(lisible, cb.equal(incident.get("analyste").get("id"), moi)));
            }
            if (Boolean.TRUE.equals(nonAssigne)) {
                tous.add(cb.and(lisible, cb.isNull(incident.get("analyste"))));
            }
            if (Boolean.TRUE.equals(declareParMoi)) {
                tous.add(cb.equal(incident.get("declarant").get("id"), moi));
            }
            if (recherche != null && !recherche.isBlank()) {
                String motif = "%" + recherche.strip().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
                        .replace("_", "\\_") + "%";
                tous.add(cb.or(cb.like(cb.lower(incident.get("titre")), motif, '\\'),
                        cb.like(cb.lower(incident.get("reference")), motif, '\\')));
            }
            requete.orderBy(ordre(incident, cb, lisible), cb.desc(incident.get("reference")));
            return cb.and(tous.toArray(Predicate[]::new));
        };
    }

    private Order ordre(Root<Incident> incident, CriteriaBuilder cb, Predicate lisible) {
        Expression<?> valeur = switch (tri == null ? Tri.DERNIERE_ACTIVITE : tri) {
            case DERNIERE_ACTIVITE -> incident.get("derniereActivite");
            case DATE_DECLARATION -> incident.get("dateDeclaration");
            case REFERENCE -> incident.get("reference");
            case GRAVITE -> rangDeGravite(incident, cb, lisible);
        };
        return Boolean.TRUE.equals(croissant) ? cb.asc(valeur) : cb.desc(valeur);
    }

    /** Critique vaut 5, Info vaut 1 ; 0 si l'incident n'est pas qualifié ou si sa gravité n'est pas lisible. */
    public static Expression<Integer> rangDeGravite(Root<Incident> incident, CriteriaBuilder cb, Predicate lisible) {
        CriteriaBuilder.Case<Integer> rang = cb.selectCase();
        for (Gravite g : Gravite.values()) {
            rang = rang.when(cb.and(lisible, cb.equal(incident.get("gravite"), g)), Gravite.values().length - g.ordinal());
        }
        return rang.otherwise(0);
    }
}
