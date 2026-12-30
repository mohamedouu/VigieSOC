package ma.vigiesoc.supervision;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import ma.vigiesoc.acces.IncidentAccessPolicy;
import ma.vigiesoc.audit.AuditService;
import ma.vigiesoc.audit.ResultatAudit;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.incident.FiltreIncident;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.incident.IncidentResumeDto;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.supervision.TableauDeBordDto.IncidentsDto;
import ma.vigiesoc.supervision.TableauDeBordDto.JourDto;
import ma.vigiesoc.utilisateur.EtatCompte;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** Tableau de bord selon le rôle (BF-19). Chaque chiffre passe par le filtre d'accès des incidents. */
@Service
public class TableauDeBordService {

    private static final int JOURS = 7;
    private static final int LIGNES_A_TRAITER = 5;

    private final IncidentRepository incidents;
    private final IncidentAccessPolicy politique;
    private final UtilisateurRepository utilisateurs;
    private final AuditService audit;
    private final Clock horloge;

    TableauDeBordService(IncidentRepository incidents, IncidentAccessPolicy politique,
                         UtilisateurRepository utilisateurs, AuditService audit, Clock horloge) {
        this.incidents = incidents;
        this.politique = politique;
        this.utilisateurs = utilisateurs;
        this.audit = audit;
        this.horloge = horloge;
    }

    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public TableauDeBordDto lire() {
        UtilisateurConnecte u = UtilisateurConnecte.actuel();
        return new TableauDeBordDto(u.peut("INCIDENT_READ") ? incidents(u) : null,
                u.peut("USER_MANAGE") ? comptes() : null, u.peut("AUDIT_READ") ? journal() : null);
    }

    private IncidentsDto incidents(UtilisateurConnecte u) {
        Specification<Incident> visibles = politique.visiblesPar(u);
        Specification<Incident> ouverts = visibles
                .and((i, requete, cb) -> cb.not(i.get("statut").in(StatutIncident.TERMINES)));
        Specification<Incident> aAssigner = visibles.and(auStatut(StatutIncident.QUALIFIE));

        Map<Gravite, Long> parGravite = new EnumMap<>(Gravite.class);
        for (Gravite gravite : Gravite.values()) {
            // La gravité fait partie de l'analyse : même filtre que la vue complète (RG-05)
            parGravite.put(gravite, incidents.count(ouverts.and(politique.analyseLisiblePar(u))
                    .and((i, requete, cb) -> cb.equal(i.get("gravite"), gravite))));
        }
        Instant plusAncien = incidents.findAll(aAssigner, PageRequest.of(0, 1, Sort.by("dateDeclaration"))).stream()
                .map(Incident::getDateDeclaration).findFirst().orElse(null);
        List<IncidentResumeDto> aTraiter = incidents.findAll(ouverts.and(politique.analyseLisiblePar(u))
                        .and(aTraiterPar(u)), PageRequest.of(0, LIGNES_A_TRAITER))
                .map(i -> IncidentResumeDto.de(i, true)).getContent();

        Instant maintenant = horloge.instant();
        Instant semaine = maintenant.minus(Duration.ofDays(JOURS));
        return new IncidentsDto(incidents.count(ouverts), incidents.count(aAssigner), plusAncien,
                incidents.count(visibles.and(auStatut(StatutIncident.RESOLU))),
                delaiMoyen(visibles, semaine, maintenant),
                delaiMoyen(visibles, semaine.minus(Duration.ofDays(JOURS)), semaine), declaresParJour(visibles),
                parGravite, aTraiter);
    }

    private static Specification<Incident> auStatut(StatutIncident statut) {
        return (i, requete, cb) -> cb.equal(i.get("statut"), statut);
    }

    private static Specification<Incident> entre(String date, Instant debut, Instant fin) {
        return (i, requete, cb) -> cb.and(cb.greaterThanOrEqualTo(i.get(date), debut), cb.lessThan(i.get(date), fin));
    }

    private Long delaiMoyen(Specification<Incident> visibles, Instant debut, Instant fin) {
        OptionalDouble moyenne = incidents.findAll(visibles.and(entre("dateResolution", debut, fin))).stream()
                .mapToLong(i -> Duration.between(i.getDateDeclaration(), i.getDateResolution()).toMinutes()).average();
        return moyenne.isPresent() ? Math.round(moyenne.getAsDouble()) : null;
    }

    private List<JourDto> declaresParJour(Specification<Incident> visibles) {
        LocalDate aujourdhui = LocalDate.now(horloge);
        return aujourdhui.minusDays(JOURS - 1L).datesUntil(aujourdhui.plusDays(1)).map(jour -> new JourDto(jour,
                incidents.count(visibles.and(entre("dateDeclaration", jour.atStartOfDay(horloge.getZone()).toInstant(),
                        jour.plusDays(1).atStartOfDay(horloge.getZone()).toInstant()))))).toList();
    }

    /** Ce qui attend une action de cette personne, du plus grave au moins grave. */
    private static Specification<Incident> aTraiterPar(UtilisateurConnecte u) {
        return (i, requete, cb) -> {
            Predicate enTraitement = i.get("statut").in(StatutIncident.EN_TRAITEMENT);
            List<Predicate> raisons = new ArrayList<>();
            raisons.add(cb.and(enTraitement, cb.equal(i.get("analyste").get("id"), u.id())));
            if (u.peut("INCIDENT_QUALIFY")) {
                raisons.add(cb.equal(i.get("statut"), StatutIncident.NOUVEAU));
            }
            if (u.peut("INCIDENT_ASSIGN")) {
                raisons.add(cb.equal(i.get("statut"), StatutIncident.QUALIFIE));
                raisons.add(cb.and(enTraitement, cb.or(cb.equal(i.get("gravite"), Gravite.CRITIQUE),
                        cb.isNotNull(i.get("escaladeLe")))));
            }
            if (u.peut("INCIDENT_CLOSE")) {
                raisons.add(cb.equal(i.get("statut"), StatutIncident.RESOLU));
            }
            requete.orderBy(cb.desc(FiltreIncident.rangDeGravite(i, cb, cb.conjunction())),
                    cb.desc(i.get("derniereActivite")));
            return cb.or(raisons.toArray(Predicate[]::new));
        };
    }

    private Map<EtatCompte, Long> comptes() {
        long actifs = utilisateurs.countByActif(true);
        long verrouilles = utilisateurs.countByActifTrueAndVerrouilleJusquaAfter(horloge.instant());
        return new EnumMap<>(Map.of(EtatCompte.ACTIF, actifs - verrouilles, EtatCompte.VERROUILLE, verrouilles,
                EtatCompte.DESACTIVE, utilisateurs.countByActif(false)));
    }

    private Map<ResultatAudit, Long> journal() {
        Instant hier = horloge.instant().minus(Duration.ofDays(1));
        return new EnumMap<>(Map.of(ResultatAudit.REFUS, audit.compter(ResultatAudit.REFUS, hier),
                ResultatAudit.ECHEC, audit.compter(ResultatAudit.ECHEC, hier)));
    }
}
