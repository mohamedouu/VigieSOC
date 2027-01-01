package ma.vigiesoc.utilisateur;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ma.vigiesoc.audit.ActionAudit;
import ma.vigiesoc.audit.JournalAudit;
import ma.vigiesoc.auth.MotsDePasse;
import ma.vigiesoc.commun.ConflitException;
import ma.vigiesoc.commun.DonneeInvalideException;
import ma.vigiesoc.commun.IntrouvableException;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.commun.PageDto;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.incident.StatutIncident;

/** Gestion des comptes par l'Administrateur (BF-05). Chaque changement est journalisé. */
@Service
public class UtilisateurService {

    private final UtilisateurRepository utilisateurs;
    private final RoleRepository roles;
    private final IncidentRepository incidents;
    private final MotsDePasse motsDePasse;
    private final JournalAudit journal;
    private final Clock horloge;

    UtilisateurService(UtilisateurRepository utilisateurs, RoleRepository roles, IncidentRepository incidents,
                       MotsDePasse motsDePasse, JournalAudit journal, Clock horloge) {
        this.utilisateurs = utilisateurs;
        this.roles = roles;
        this.incidents = incidents;
        this.motsDePasse = motsDePasse;
        this.journal = journal;
        this.horloge = horloge;
    }

    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @Transactional(readOnly = true)
    public PageDto<UtilisateurDto> lister(int page, int taille) {
        Page<Utilisateur> comptes = utilisateurs
                .findAllBy(PageRequest.of(page, taille, Sort.by("nomComplet", "identifiant")));
        return new PageDto<>(comptes.map(u -> UtilisateurDto.de(u, horloge.instant())).getContent(), page, taille,
                comptes.getTotalElements());
    }

    /** Le mot de passe temporaire est créé par le serveur et montré une seule fois. */
    @PreAuthorize("hasAuthority('USER_MANAGE')")
    @Transactional
    public CompteCreeDto creer(CreationCompteRequete demande) {
        if (utilisateurs.existsByIdentifiant(demande.identifiant())) {
            throw new ConflitException("Cet identifiant est déjà utilisé.");
        }
        Role role = chercherRole(demande.role());
        NiveauClassification habilitation = habilitationPour(role, demande.habilitation(), null);
        String motDePasse = motsDePasse.genererTemporaire();
        Utilisateur compte = utilisateurs.save(new Utilisateur(demande.identifiant(), demande.nomComplet().strip(),
                demande.email(), role, habilitation, motsDePasse.hacher(motDePasse), horloge.instant()));
        journal.succes(ActionAudit.COMPTE_CREE, ressource(compte),
                "rôle " + role.getCode() + ", habilitation " + texte(habilitation));
        return new CompteCreeDto(UtilisateurDto.de(compte, horloge.instant()), motDePasse);
    }

    /** RG-08 est vérifiée par la règle A5. Désactiver un compte est toujours possible (compte compromis). */
    @PreAuthorize("hasAuthority('USER_MANAGE') and @incidentAccessPolicy.peutModifierCompte(principal, #id, #demande)")
    @Transactional
    public UtilisateurDto modifier(UUID id, ModificationCompteRequete demande) {
        if (Boolean.FALSE.equals(demande.actif()) || demande.role() != null) {
            garderUnAdministrateur(id, demande);
        }
        Utilisateur compte = utilisateurs.chercherEtVerrouiller(id)
                .orElseThrow(() -> new IntrouvableException("Ce compte n'existe pas."));
        modifierDroits(compte, demande);
        if (demande.actif() != null && demande.actif() != compte.isActif()) {
            compte.changerEtat(demande.actif());
            journal.succes(demande.actif() ? ActionAudit.COMPTE_REACTIVE : ActionAudit.COMPTE_DESACTIVE,
                    ressource(compte), null);
        }
        if (demande.nomComplet() != null || demande.email() != null) {
            compte.modifierProfil(demande.nomComplet() == null ? compte.getNomComplet() : demande.nomComplet().strip(),
                    demande.email() == null ? compte.getEmail() : demande.email());
            journal.succes(ActionAudit.COMPTE_MODIFIE, ressource(compte), "nom ou adresse e-mail");
        }
        return UtilisateurDto.de(compte, horloge.instant());
    }

    /**
     * BF-28 : mot de passe ou téléphone perdu. Le compte repart avec un mot de passe temporaire, sans MFA ni verrou,
     * et ses sessions ouvertes sont fermées. Jamais son propre compte : règle A5.
     */
    @PreAuthorize("hasAuthority('USER_MANAGE') and @incidentAccessPolicy.peutReinitialiserCompte(principal, #id)")
    @Transactional
    public CompteReinitialiseDto reinitialiser(UUID id) {
        Utilisateur compte = utilisateurs.chercherEtVerrouiller(id)
                .orElseThrow(() -> new IntrouvableException("Ce compte n'existe pas."));
        String motDePasse = motsDePasse.genererTemporaire();
        compte.reinitialiser(motsDePasse.hacher(motDePasse), horloge.instant());
        journal.succes(ActionAudit.COMPTE_REINITIALISE, ressource(compte), null);
        return new CompteReinitialiseDto(motDePasse);
    }

    /**
     * RG-08 empêche un administrateur de se désactiver, mais pas deux administrateurs de se désactiver l'un l'autre au
     * même moment. Les comptes administrateurs sont donc verrouillés avant ce contrôle.
     */
    private void garderUnAdministrateur(UUID id, ModificationCompteRequete demande) {
        List<Utilisateur> administrateurs = utilisateurs.verrouillerAdministrateursActifs();
        boolean perdUnAdministrateur = Boolean.FALSE.equals(demande.actif()) || !"ADMINISTRATEUR".equals(demande.role());
        if (perdUnAdministrateur && administrateurs.size() == 1 && administrateurs.getFirst().getId().equals(id)) {
            throw new ConflitException("Ce compte est le dernier administrateur actif.");
        }
    }

    private void modifierDroits(Utilisateur compte, ModificationCompteRequete demande) {
        Role ancienRole = compte.getRole();
        Role role = demande.role() == null ? ancienRole : chercherRole(demande.role());
        NiveauClassification ancienne = compte.getHabilitation();
        NiveauClassification habilitation = habilitationPour(role, demande.habilitation(), ancienne);

        if (!role.getCode().equals(ancienRole.getCode())) {
            refuserSiIncidents(incidents.countByAnalysteIdAndStatutIn(compte.getId(), StatutIncident.EN_TRAITEMENT));
            compte.changerRole(role);
            journal.succes(ActionAudit.ROLE_MODIFIE, ressource(compte), ancienRole.getCode() + " -> " + role.getCode());
        }
        if (!Objects.equals(habilitation, ancienne)) {
            refuserSiIncidents(incidents.countByAnalysteIdAndStatutInAndClassificationNotIn(compte.getId(),
                    StatutIncident.EN_TRAITEMENT, NiveauClassification.lisiblesAvec(habilitation)));
            compte.changerHabilitation(habilitation);
            journal.succes(ActionAudit.HABILITATION_MODIFIEE, ressource(compte),
                    texte(ancienne) + " -> " + texte(habilitation));
        }
    }

    /**
     * RG-19 : un analyste garde le rôle et l'habilitation nécessaires pour ses incidents en traitement. Le compte est
     * déjà verrouillé : aucun incident ne peut lui être assigné entre ce contrôle et la fin de la transaction.
     */
    private static void refuserSiIncidents(long nombre) {
        if (nombre > 0) {
            throw new ConflitException("Ce changement est impossible : " + nombre + " incident(s) en traitement "
                    + "doivent d'abord être réassignés.");
        }
    }

    /** Un rôle qui lit des incidents a une habilitation ; l'Administrateur et l'Auditeur n'en ont pas. */
    private static NiveauClassification habilitationPour(Role role, NiveauClassification demandee,
                                                         NiveauClassification actuelle) {
        if (!role.possede("INCIDENT_READ")) {
            if (demandee != null) {
                throw new DonneeInvalideException("Le rôle " + role.getLibelle() + " n'a pas d'habilitation.");
            }
            return null;
        }
        NiveauClassification habilitation = demandee == null ? actuelle : demandee;
        if (habilitation == null) {
            throw new DonneeInvalideException("Une habilitation est obligatoire pour le rôle " + role.getLibelle() + ".");
        }
        return habilitation;
    }

    private Role chercherRole(String code) {
        return roles.findById(code).orElseThrow(() -> new DonneeInvalideException("Ce rôle n'existe pas."));
    }

    private static String ressource(Utilisateur compte) {
        return "compte " + compte.getIdentifiant();
    }

    private static String texte(NiveauClassification habilitation) {
        return habilitation == null ? "aucune" : habilitation.name();
    }
}
