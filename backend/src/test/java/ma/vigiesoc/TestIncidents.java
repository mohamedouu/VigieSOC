package ma.vigiesoc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.DeclarationRequete;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.ImpactFonctionnel;
import ma.vigiesoc.incident.ImpactInformation;
import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.IncidentRepository;
import ma.vigiesoc.incident.StatutIncident;
import ma.vigiesoc.utilisateur.Utilisateur;

/** Comptes et incidents prêts à l'emploi pour les tests qui passent par l'API. */
public abstract class TestIncidents extends TestIntegration {

    protected static final String DECLARATION = """
            {"titre":"%s","description":"%s","elementsTechniques":"PC-12","natureDeclaree":"FRAUD",
             "fichiersChiffres":false,"impactFonctionnel":"FAIBLE","impactInformation":"SUSPECTE"}""";

    @Autowired
    protected IncidentRepository incidents;
    protected Utilisateur declarant;
    protected Utilisateur analyste;
    protected Utilisateur responsable;

    @BeforeEach
    void creerLesComptes() {
        declarant = creerCompte("DECLARANT", NiveauClassification.INTERNE);
        analyste = creerCompte("ANALYSTE", NiveauClassification.CONFIDENTIEL);
        responsable = creerCompte("RESPONSABLE", NiveauClassification.SECRET);
    }

    /** Incident amené au statut voulu par les vraies transitions de l'entité. */
    protected Incident creerIncident(StatutIncident statut, NiveauClassification niveau) {
        return creerIncident(declarant, statut, niveau, Gravite.MOYENNE, analyste);
    }

    protected Incident creerIncident(Utilisateur auteur, StatutIncident statut, NiveauClassification niveau,
                                     Gravite gravite, Utilisateur traitant) {
        String reference = "TST-" + UUID.randomUUID().toString().substring(0, 12);
        return incidents.save(construire(reference, auteur, statut, niveau, gravite, traitant, horloge.instant()));
    }

    public static Incident construire(String reference, Utilisateur auteur, StatutIncident statut,
                                      NiveauClassification niveau, Gravite gravite, Utilisateur traitant, Instant t) {
        Incident i = new Incident(reference, auteur, new DeclarationRequete("Titre " + reference, "Description",
                null, CategorieEnisa.FRAUD, false, ImpactFonctionnel.FAIBLE, ImpactInformation.SUSPECTE), t);
        if (statut == StatutIncident.NOUVEAU) {
            return i;
        }
        i.qualifier(CategorieEnisa.FRAUD, gravite, niveau, Set.of(), t);
        if (statut == StatutIncident.QUALIFIE) {
            return i;
        }
        if (statut == StatutIncident.REJETE) {
            i.rejeter("Faux positif", false, t);
            return i;
        }
        i.assigner(traitant, t);
        if (statut == StatutIncident.ASSIGNE) {
            return i;
        }
        i.demarrer(t);
        if (statut == StatutIncident.EN_COURS) {
            return i;
        }
        i.resoudre(traitant, "Compte rendu", t);
        if (statut == StatutIncident.CLOTURE) {
            i.cloturer(null, false, t);
        }
        return i;
    }

    protected Incident recharger(Incident incident) {
        return incidents.findById(incident.getId()).orElseThrow();
    }

    protected ResultActions poster(Utilisateur u, String adresse, String corps) throws Exception {
        return mvc.perform(post(adresse).with(connecte(u)).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    protected ResultActions agir(Utilisateur u, Incident incident, String action, String corps) throws Exception {
        return poster(u, "/api/incidents/" + incident.getId() + "/" + action, corps);
    }

    protected ResultActions lire(Utilisateur u, Object incidentId) throws Exception {
        return mvc.perform(get("/api/incidents/" + incidentId).with(connecte(u)));
    }
}
