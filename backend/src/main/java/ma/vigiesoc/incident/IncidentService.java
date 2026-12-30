package ma.vigiesoc.incident;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.vigiesoc.acces.IncidentAccessPolicy;
import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.auth.UtilisateurConnecte;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.commun.PageDto;
import ma.vigiesoc.demande.DemandeModificationRepository;
import ma.vigiesoc.demande.StatutDemande;
import ma.vigiesoc.incident.IncidentDto.AnalyseDto;
import ma.vigiesoc.incident.IncidentDto.CommentaireDto;
import ma.vigiesoc.incident.IncidentDto.EvenementDto;
import ma.vigiesoc.incident.IncidentDto.IndicateurDto;
import ma.vigiesoc.qualification.CalculProposition;
import ma.vigiesoc.utilisateur.Utilisateur;
import ma.vigiesoc.utilisateur.UtilisateurRepository;

/**
 * Traitement des incidents (BF-06 à BF-16). Chaque méthode est protégée deux fois : permission du rôle (RBAC), puis
 * règle sur cet incident précis (ABAC). Le statut est vérifié ensuite par l'entité.
 */
@Service
public class IncidentService {

    private final IncidentRepository incidents;
    private final CommentaireRepository commentaires;
    private final IndicateurRepository indicateurs;
    private final EvenementChronologieRepository chronologie;
    private final DemandeModificationRepository demandes;
    private final UtilisateurRepository utilisateurs;
    private final IncidentAccessPolicy politique;
    private final CalculProposition calcul;
    private final SuiviIncident suivi;
    private final Clock horloge;

    IncidentService(IncidentRepository incidents, CommentaireRepository commentaires, IndicateurRepository indicateurs,
                    EvenementChronologieRepository chronologie, DemandeModificationRepository demandes,
                    UtilisateurRepository utilisateurs, IncidentAccessPolicy politique, CalculProposition calcul,
                    SuiviIncident suivi, Clock horloge) {
        this.incidents = incidents;
        this.commentaires = commentaires;
        this.indicateurs = indicateurs;
        this.chronologie = chronologie;
        this.demandes = demandes;
        this.utilisateurs = utilisateurs;
        this.politique = politique;
        this.calcul = calcul;
        this.suivi = suivi;
        this.horloge = horloge;
    }

    /** Identifiant et référence d'un incident qui vient d'être déclaré. */
    public record IncidentDeclareDto(UUID id, String reference) {
    }

    @PreAuthorize("hasAuthority('INCIDENT_CREATE')")
    @Transactional
    public IncidentDeclareDto declarer(DeclarationRequete demande) {
        if (demande.natureDeclaree() == CategorieEnisa.TEST) {
            throw new DonneeInvalideException("La nature « Exercice » est réservée au SOC.");
        }
        String reference = "INC-%d-%04d".formatted(LocalDate.now(horloge).getYear(), incidents.prochainNumero());
        Incident incident = incidents.save(new Incident(reference, moi(), demande, horloge.instant()));
        calcul.calculer(incident);
        suivi.noter(incident, TypeEvenement.DECLARATION, "a déclaré l'incident", ActionAudit.INCIDENT_DECLARE, null);
        return new IncidentDeclareDto(incident.getId(), reference);
    }

    /** Le filtre d'accès est dans la requête SQL : ni la page ni le total ne comptent un incident interdit. */
    @PreAuthorize("hasAuthority('INCIDENT_READ')")
    @Transactional(readOnly = true)
    public PageDto<IncidentResumeDto> lister(FiltreIncident filtre, int page, int taille) {
        UtilisateurConnecte u = UtilisateurConnecte.actuel();
        Page<Incident> resultat = incidents.findAll(
                politique.visiblesPar(u).and(filtre.criteres(u.id(), politique.analyseLisiblePar(u))),
                PageRequest.of(page, taille));
        return new PageDto<>(resultat.map(i -> IncidentResumeDto.de(i, politique.voitAnalyse(u, i))).getContent(), page,
                taille, resultat.getTotalElements());
    }

    @PreAuthorize("hasAuthority('INCIDENT_READ') and @incidentAccessPolicy.peutLire(principal, #id)")
    @Transactional(readOnly = true)
    public IncidentDto lire(UUID id) {
        UtilisateurConnecte u = UtilisateurConnecte.actuel();
        Incident i = charger(id);
        boolean complet = politique.voitAnalyse(u, i);
        return new IncidentDto(i.getId(), i.getReference(), i.getTitre(), i.getDescription(), i.getElementsTechniques(),
                i.getNatureDeclaree(), i.isFichiersChiffres(), i.getImpactFonctionnel(), i.getImpactInformation(),
                i.getSource(), PersonneDto.de(i.getDeclarant()), i.getStatut(), i.getDateDeclaration(),
                i.getDateResolution(), i.getDateCloture(), i.getDerniereActivite(),
                commentaires.findByIncidentIdOrderByDateCreation(id).stream()
                        .filter(c -> complet || c.getAuteur().getId().equals(u.id()))
                        .map(c -> new CommentaireDto(c.getId(), PersonneDto.de(c.getAuteur()), c.getContenu(),
                                c.getDateCreation())).toList(),
                chronologie.findByIncidentIdOrderByDate(id).stream()
                        .map(e -> complet ? evenementComplet(e) : evenementNeutre(e)).filter(Objects::nonNull).toList(),
                complet ? analyse(i) : null);
    }

    private AnalyseDto analyse(Incident i) {
        return new AnalyseDto(i.getCategorie(), i.getGravite(), i.getClassification(), i.getRecuperabilite(),
                i.getTechniques().stream().map(TechniqueDto::de).sorted(Comparator.comparing(TechniqueDto::identifiant))
                        .toList(),
                PersonneDto.de(i.getAnalyste()), PersonneDto.de(i.getResoluPar()), PersonneDto.de(i.getCloturePar()),
                i.getEscaladeLe(), i.getCompteRendu(), i.getMotifRejet(),
                indicateurs.findByIncidentIdOrderByType(i.getId()).stream()
                        .map(x -> new IndicateurDto(x.getType(), x.getValeur())).toList());
    }

    private static EvenementDto evenementComplet(EvenementChronologie e) {
        return new EvenementDto(e.getType(), e.getDate(), e.getDescription(), PersonneDto.de(e.getAuteur()),
                e.getValeurAvant(), e.getValeurApres());
    }

    private static EvenementDto evenementNeutre(EvenementChronologie e) {
        return e.getType().getPhraseNeutre() == null ? null
                : new EvenementDto(e.getType(), e.getDate(), e.getType().getPhraseNeutre(), null, null, null);
    }

    /** Analystes assez habilités, sauf celui qui a déjà l'incident (BF-10, RG-17). */
    @PreAuthorize("hasAuthority('INCIDENT_ASSIGN') and @incidentAccessPolicy.peutLireAnalyse(principal, #id)")
    @Transactional(readOnly = true)
    public List<AnalysteDto> analystesPossibles(UUID id) {
        Incident incident = charger(id);
        List<NiveauClassification> niveauxSuffisants = Arrays.stream(NiveauClassification.values())
                .filter(n -> n.couvre(incident.getClassification())).toList();
        Map<UUID, Long> charges = incidents.compterParAnalyste(StatutIncident.EN_TRAITEMENT,
                        NiveauClassification.lisiblesAvec(UtilisateurConnecte.actuel().habilitation())).stream()
                .collect(Collectors.toMap(IncidentRepository.ChargeAnalyste::getAnalysteId,
                        IncidentRepository.ChargeAnalyste::getNombre));
        return utilisateurs.chercherActifsAvecPermission("INCIDENT_RESOLVE", niveauxSuffisants).stream()
                .filter(a -> !incident.estAssigneA(a.getId()))
                .map(a -> new AnalysteDto(a.getId(), a.getNomComplet(), a.getHabilitation(),
                        charges.getOrDefault(a.getId(), 0L)))
                .sorted(Comparator.comparingLong(AnalysteDto::incidentsOuverts))
                .toList();
    }

    /** Première affectation d'un incident qualifié, ou réassignation d'un incident en traitement. */
    @PreAuthorize("hasAuthority('INCIDENT_ASSIGN') and @incidentAccessPolicy.peutAffecter(principal, #id, #analysteId)")
    @Transactional
    public void affecter(UUID id, UUID analysteId) {
        Incident incident = charger(id);
        Utilisateur analyste = utilisateurs.getReferenceById(analysteId);
        Utilisateur ancien = incident.getAnalyste();
        if (ancien == null) {
            incident.assigner(analyste, horloge.instant());
            suivi.noter(incident, TypeEvenement.AFFECTATION, "a assigné l'incident à " + analyste.getNomComplet(),
                    ActionAudit.INCIDENT_ASSIGNE, analyste.getIdentifiant());
        } else {
            incident.reassigner(analyste, horloge.instant());
            suivi.noter(incident, TypeEvenement.REAFFECTATION, "a réassigné l'incident à " + analyste.getNomComplet(),
                    ActionAudit.INCIDENT_REASSIGNE, ancien.getIdentifiant() + " -> " + analyste.getIdentifiant());
        }
    }

    @PreAuthorize("hasAuthority('INCIDENT_START') and @incidentAccessPolicy.peutDemarrer(principal, #id)")
    @Transactional
    public void demarrer(UUID id) {
        Incident incident = charger(id);
        incident.demarrer(horloge.instant());
        suivi.noter(incident, TypeEvenement.DEMARRAGE, "a démarré le traitement", ActionAudit.INCIDENT_DEMARRE, null);
    }

    @PreAuthorize("hasAuthority('INCIDENT_ESCALATE') and @incidentAccessPolicy.peutEscalader(principal, #id)")
    @Transactional
    public void escalader(UUID id) {
        Incident incident = charger(id);
        incident.escalader(horloge.instant());
        suivi.noter(incident, TypeEvenement.ESCALADE, "a escaladé l'incident au Responsable SOC",
                ActionAudit.INCIDENT_ESCALADE, null);
    }

    @PreAuthorize("hasAuthority('INCIDENT_RESOLVE') and @incidentAccessPolicy.peutResoudre(principal, #id)")
    @Transactional
    public void resoudre(UUID id, String compteRendu) {
        Incident incident = charger(id);
        incident.resoudre(moi(), compteRendu, horloge.instant());
        suivi.noter(incident, TypeEvenement.RESOLUTION, "a résolu l'incident", ActionAudit.INCIDENT_RESOLU, null);
    }

    @PreAuthorize("hasAuthority('INCIDENT_REJECT') and @incidentAccessPolicy.peutRejeter(principal, #id)")
    @Transactional
    public void rejeter(UUID id, String motif) {
        Incident incident = charger(id);
        incident.rejeter(motif, demandeEnAttente(id), horloge.instant());
        suivi.noter(incident, TypeEvenement.REJET, "a rejeté l'incident", ActionAudit.INCIDENT_REJETE, null);
    }

    @PreAuthorize("hasAuthority('INCIDENT_CLOSE') and @incidentAccessPolicy.peutCloturer(principal, #id)")
    @Transactional
    public void cloturer(UUID id) {
        Incident incident = charger(id);
        incident.cloturer(moi(), demandeEnAttente(id), horloge.instant());
        suivi.noter(incident, TypeEvenement.CLOTURE, "a clôturé l'incident", ActionAudit.INCIDENT_CLOTURE, null);
    }

    /** Changer la classification après la qualification (RG-16, RG-17). Donner un analyste demande INCIDENT_ASSIGN. */
    @PreAuthorize("hasAuthority('INCIDENT_QUALIFY') and (#analysteId == null or hasAuthority('INCIDENT_ASSIGN')) "
            + "and @incidentAccessPolicy.peutReclasser(principal, #id, #niveau, #analysteId)")
    @Transactional
    public void reclasser(UUID id, NiveauClassification niveau, UUID analysteId) {
        Incident incident = charger(id);
        NiveauClassification avant = incident.getClassification();
        if (incident.getAnalyste() != null) {
            // Son habilitation ne doit pas être abaissée pendant qu'on la compare au nouveau niveau
            utilisateurs.chercherEtVerrouiller(incident.getAnalyste().getId());
        }
        Utilisateur analyste = analysteId == null ? null : utilisateurs.getReferenceById(analysteId);
        incident.reclasser(niveau, analyste, horloge.instant());
        suivi.noter(incident, TypeEvenement.RECLASSEMENT,
                "a reclassé l'incident : " + avant.getLibelle() + " → " + niveau.getLibelle()
                        + (analyste == null ? "" : ", confié à " + analyste.getNomComplet()),
                ActionAudit.INCIDENT_RECLASSE,
                avant + " -> " + niveau + (analyste == null ? "" : ", analyste " + analyste.getIdentifiant()));
    }

    @PreAuthorize("hasAuthority('COMMENT_CREATE') and @incidentAccessPolicy.peutCommenter(principal, #id)")
    @Transactional
    public void commenter(UUID id, String contenu) {
        Incident incident = charger(id);
        incident.noterActivite(horloge.instant());
        commentaires.save(new Commentaire(incident, moi(), contenu, horloge.instant()));
        suivi.noter(incident, TypeEvenement.COMMENTAIRE, "a ajouté un commentaire", ActionAudit.COMMENTAIRE_AJOUTE,
                null);
    }

    @PreAuthorize("hasAuthority('INCIDENT_RESOLVE') and @incidentAccessPolicy.peutAjouterIndicateur(principal, #id)")
    @Transactional
    public void ajouterIndicateur(UUID id, String type, String valeur) {
        Incident incident = charger(id);
        incident.noterActivite(horloge.instant());
        indicateurs.save(new Indicateur(incident, type.strip(), valeur.strip()));
        suivi.noter(incident, TypeEvenement.INDICATEUR, "a ajouté un indicateur", ActionAudit.INDICATEUR_AJOUTE, null);
    }

    /** RG-18. Une demande créée au même moment change la version de l'incident : une des deux actions échoue. */
    private boolean demandeEnAttente(UUID id) {
        return demandes.existsByIncidentIdAndStatut(id, StatutDemande.EN_ATTENTE);
    }

    /** Toujours présent : la politique d'accès vient de le charger dans la même transaction. */
    private Incident charger(UUID id) {
        return incidents.findById(id).orElseThrow();
    }

    private Utilisateur moi() {
        return utilisateurs.getReferenceById(UtilisateurConnecte.actuel().id());
    }
}
