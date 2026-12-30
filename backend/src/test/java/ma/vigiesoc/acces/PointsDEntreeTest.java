package ma.vigiesoc.acces;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import ma.vigiesoc.TestIncidents;

/**
 * Refus par défaut (ES-05) : parcourt tous les points d'entrée de l'application. Un nouveau point d'entrée sans
 * permission, ou absent des listes ci-dessous, fait échouer ce test.
 */
class PointsDEntreeTest extends TestIncidents {

    /** Accessibles sans connexion complète : ces étapes vérifient elles-mêmes la session partielle. */
    private static final Set<String> PUBLICS = Set.of("POST /api/auth/connexion", "POST /api/auth/mot-de-passe",
            "POST /api/auth/mfa/enrolement", "POST /api/auth/mfa/activation", "POST /api/auth/mfa/verification",
            "POST /api/auth/deconnexion");
    /** Accessibles à toute personne connectée ; le contenu du tableau de bord dépend de ses permissions. */
    private static final Set<String> SANS_PERMISSION = Set.of("GET /api/auth/moi", "GET /api/tableau-de-bord");

    /** Corps valable, pour que la requête arrive jusqu'au contrôle des permissions. */
    private static final Map<String, String> CORPS = Map.ofEntries(
            entry("POST /api/incidents", DECLARATION.formatted("t", "d")),
            entry("POST /api/incidents/{id}/affectation", "{\"analysteId\":\"" + UUID.randomUUID() + "\"}"),
            entry("POST /api/incidents/{id}/resolution", "{\"compteRendu\":\"x\"}"),
            entry("POST /api/incidents/{id}/rejet", "{\"motif\":\"x\"}"),
            entry("POST /api/incidents/{id}/reclassement", "{\"classification\":\"PUBLIC\"}"),
            entry("POST /api/incidents/{id}/commentaires", "{\"contenu\":\"x\"}"),
            entry("POST /api/incidents/{id}/indicateurs", "{\"type\":\"x\",\"valeur\":\"x\"}"),
            entry("POST /api/incidents/{id}/proposition/recalcul", "{\"recuperabilite\":\"REGULIERE\"}"),
            entry("POST /api/incidents/{id}/qualification", "{\"categorie\":\"FRAUD\",\"gravite\":\"INFO\","
                    + "\"classification\":\"INTERNE\",\"techniques\":[]}"),
            entry("POST /api/incidents/{id}/demandes",
                    "{\"champ\":\"TITRE\",\"nouvelleValeur\":\"x\",\"justification\":\"x\"}"),
            entry("POST /api/incidents/{id}/demandes/{demandeId}/refus", "{\"motif\":\"x\"}"),
            entry("POST /api/utilisateurs", "{\"nomComplet\":\"x\",\"identifiant\":\"xxx\","
                    + "\"email\":\"x@exemple.test\",\"role\":\"AUDITEUR\"}"),
            entry("PATCH /api/utilisateurs/{id}", "{}"));

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping adresses;

    @Test
    void toutPointDEntree_demandeUneConnexionEtUnePermission() throws Exception {
        executerCommeProprietaire("INSERT INTO app.role (code, libelle) VALUES ('SANS_DROIT', 'Rôle de test') "
                + "ON CONFLICT DO NOTHING");
        RequestPostProcessor sansDroit = connecte(creerCompte("SANS_DROIT", null));
        Set<String> trouves = new TreeSet<>();
        Map<String, String> fautes = new TreeMap<>();

        for (RequestMappingInfo adresse : adresses.getHandlerMethods().keySet()) {
            String chemin = adresse.getPatternValues().iterator().next();
            if (chemin.equals("/error")) {
                continue; // page d'erreur interne de Spring Boot
            }
            String methode = adresse.getMethodsCondition().getMethods().iterator().next().name();
            String entree = methode + " " + chemin;
            trouves.add(entree);
            if (PUBLICS.contains(entree)) {
                continue;
            }
            int anonyme = appeler(methode, chemin, entree, jetonCsrf());
            int connecte = appeler(methode, chemin, entree, sansDroit);
            if (anonyme != 401 || connecte != (SANS_PERMISSION.contains(entree) ? 200 : 403)) {
                fautes.put(entree, "anonyme " + anonyme + ", connecté sans permission " + connecte);
            }
        }
        assertThat(fautes).isEmpty();
        assertThat(trouves).containsAll(PUBLICS).containsAll(SANS_PERMISSION).containsAll(CORPS.keySet());
    }

    private int appeler(String methode, String chemin, String entree, RequestPostProcessor qui) throws Exception {
        String adresse = chemin.replaceAll("\\{\\w+}", UUID.randomUUID().toString());
        return mvc.perform(request(HttpMethod.valueOf(methode), adresse).with(qui)
                .contentType(MediaType.APPLICATION_JSON).content(CORPS.getOrDefault(entree, "")))
                .andReturn().getResponse().getStatus();
    }
}
