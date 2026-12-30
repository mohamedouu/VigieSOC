package ma.vigiesoc.qualification;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.incident.Recuperabilite;
import ma.vigiesoc.incident.SuiviIncident;
import ma.vigiesoc.incident.TechniqueDto;
import ma.vigiesoc.incident.TechniqueMitre;
import ma.vigiesoc.incident.TechniqueMitreRepository;
import ma.vigiesoc.incident.TypeEvenement;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/** Tri d'un incident par le SOC (BF-09, BF-26, BF-27). */
@Service
public class QualificationService {

    private final IncidentRepository incidents;
    private final PropositionQualificationRepository propositions;
    private final TechniqueMitreRepository techniques;
    private final UtilisateurRepository utilisateurs;
    private final CalculProposition calcul;
    private final SuiviIncident suivi;
    private final Clock horloge;

    QualificationService(IncidentRepository incidents, PropositionQualificationRepository propositions,
                         TechniqueMitreRepository techniques, UtilisateurRepository utilisateurs,
                         CalculProposition calcul, SuiviIncident suivi, Clock horloge) {
        this.incidents = incidents;
        this.propositions = propositions;
        this.techniques = techniques;
        this.utilisateurs = utilisateurs;
        this.calcul = calcul;
        this.suivi = suivi;
        this.horloge = horloge;
    }

    @PreAuthorize("hasAuthority('INCIDENT_QUALIFY') and @incidentAccessPolicy.peutLireAnalyse(principal, #id)")
    @Transactional(readOnly = true)
    public PropositionDto lireProposition(UUID id) {
        List<TechniqueDto> possibles = techniques.findAll(Sort.by("identifiant")).stream().map(TechniqueDto::de)
                .toList();
        return PropositionDto.de(propositions.findByIncidentId(id).orElseThrow(), possibles);
    }

    /** L'analyste répond à la question 4 ; possible seulement avant la qualification. */
    @PreAuthorize("hasAuthority('INCIDENT_QUALIFY') and @incidentAccessPolicy.peutRecalculer(principal, #id)")
    @Transactional
    public void recalculer(UUID id, Recuperabilite recuperabilite) {
        Incident incident = incidents.findById(id).orElseThrow();
        incident.renseignerRecuperabilite(recuperabilite, horloge.instant());
        calcul.calculer(incident);
        suivi.noter(incident, TypeEvenement.PROPOSITION_RECALCULEE, "a renseigné la récupérabilité ; "
                + "la proposition de qualification a été recalculée", ActionAudit.PROPOSITION_RECALCULEE,
                "récupérabilité " + recuperabilite);
    }

    /** RG-15 : une personne valide ou corrige. RG-16 est vérifiée par la règle A8. */
    @PreAuthorize("hasAuthority('INCIDENT_QUALIFY') "
            + "and @incidentAccessPolicy.peutQualifier(principal, #id, #demande.classification())")
    @Transactional
    public void qualifier(UUID id, QualificationRequete demande) {
        Incident incident = incidents.findById(id).orElseThrow();
        PropositionQualification proposition = propositions.findByIncidentId(id).orElseThrow();
        Set<TechniqueMitre> choisies = new HashSet<>(techniques.findAllById(demande.techniques()));
        if (choisies.size() != demande.techniques().size()) {
            throw new DonneeInvalideException("Une technique ATT&CK n'existe pas dans la liste.");
        }
        incident.qualifier(demande.categorie(), demande.gravite(), demande.classification(), choisies,
                horloge.instant());

        boolean corrigee = proposition.estCorrigeePar(demande.categorie(), demande.gravite(), demande.classification(),
                choisies);
        if (corrigee && (demande.justification() == null || demande.justification().isBlank())) {
            throw new DonneeInvalideException("Une correction de la proposition doit être justifiée.");
        }
        proposition.decider(corrigee ? StatutProposition.CORRIGEE : StatutProposition.VALIDEE,
                corrigee ? demande.justification().strip() : null,
                utilisateurs.getReferenceById(UtilisateurConnecte.actuel().id()), horloge.instant());
        suivi.noter(incident, TypeEvenement.QUALIFICATION, description(demande, proposition),
                corrigee ? ActionAudit.QUALIFICATION_CORRIGEE : ActionAudit.QUALIFICATION_VALIDEE,
                detailAudit(demande, proposition));
    }

    private static String description(QualificationRequete d, PropositionQualification p) {
        String correction = d.gravite() == p.getGravite() ? ""
                : " (proposition : " + p.getGravite().getLibelle() + ")";
        return "a qualifié l'incident : gravité " + d.gravite().getLibelle() + correction + ", classification "
                + d.classification().getLibelle();
    }

    /** ES-20 : valeurs proposées puis validées. La justification, texte libre, reste chiffrée avec la proposition. */
    private static String detailAudit(QualificationRequete d, PropositionQualification p) {
        String technique = p.getTechnique() == null ? "aucune" : p.getTechnique().getIdentifiant();
        return "proposé : %s, %s, %s, %s -> validé : %s, %s, %s, %s".formatted(p.getCategorie(), p.getGravite(),
                p.getClassification(), technique, d.categorie(), d.gravite(), d.classification(),
                d.techniques().isEmpty() ? "aucune" : d.techniques().stream().sorted().collect(Collectors.joining(" ")));
    }
}
