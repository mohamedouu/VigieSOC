package ma.vigiesoc.incident;

import java.util.List;
import java.util.UUID;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.commun.PageDto;
import ma.vigiesoc.incident.IncidentService.IncidentDeclareDto;

@RestController
@RequestMapping("/api/incidents")
class IncidentController {

    private final IncidentService service;

    IncidentController(IncidentService service) {
        this.service = service;
    }

    record AffectationRequete(@NotNull UUID analysteId) {
    }

    record ResolutionRequete(@NotBlank @Size(max = DeclarationRequete.TEXTE_MAX) String compteRendu) {
    }

    record RejetRequete(@NotBlank @Size(max = 1000) String motif) {
    }

    /** L'analyste est donné seulement si le niveau dépasse l'habilitation de l'analyste actuel (RG-17). */
    record ReclassementRequete(@NotNull NiveauClassification classification, UUID analysteId) {
    }

    record CommentaireRequete(@NotBlank @Size(max = 2000) String contenu) {
    }

    record IndicateurRequete(@NotBlank @Size(max = 50) @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String type,
                             @NotBlank @Size(max = 500) String valeur) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    IncidentDeclareDto declarer(@Valid @RequestBody DeclarationRequete demande) {
        return service.declarer(demande);
    }

    @GetMapping
    PageDto<IncidentResumeDto> lister(@Valid @ParameterObject FiltreIncident filtre,
                                      @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                      @RequestParam(defaultValue = "15") @Min(1) @Max(100) int taille) {
        return service.lister(filtre, page, taille);
    }

    @GetMapping("/{id}")
    IncidentDto lire(@PathVariable UUID id) {
        return service.lire(id);
    }

    @GetMapping("/{id}/analystes-possibles")
    List<AnalysteDto> analystesPossibles(@PathVariable UUID id) {
        return service.analystesPossibles(id);
    }

    @PostMapping("/{id}/affectation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void affecter(@PathVariable UUID id, @Valid @RequestBody AffectationRequete demande) {
        service.affecter(id, demande.analysteId());
    }

    @PostMapping("/{id}/demarrage")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void demarrer(@PathVariable UUID id) {
        service.demarrer(id);
    }

    @PostMapping("/{id}/escalade")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void escalader(@PathVariable UUID id) {
        service.escalader(id);
    }

    @PostMapping("/{id}/resolution")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resoudre(@PathVariable UUID id, @Valid @RequestBody ResolutionRequete demande) {
        service.resoudre(id, demande.compteRendu());
    }

    @PostMapping("/{id}/rejet")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rejeter(@PathVariable UUID id, @Valid @RequestBody RejetRequete demande) {
        service.rejeter(id, demande.motif());
    }

    @PostMapping("/{id}/cloture")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cloturer(@PathVariable UUID id) {
        service.cloturer(id);
    }

    @PostMapping("/{id}/reclassement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reclasser(@PathVariable UUID id, @Valid @RequestBody ReclassementRequete demande) {
        service.reclasser(id, demande.classification(), demande.analysteId());
    }

    @PostMapping("/{id}/commentaires")
    @ResponseStatus(HttpStatus.CREATED)
    void commenter(@PathVariable UUID id, @Valid @RequestBody CommentaireRequete demande) {
        service.commenter(id, demande.contenu());
    }

    @PostMapping("/{id}/indicateurs")
    @ResponseStatus(HttpStatus.CREATED)
    void ajouterIndicateur(@PathVariable UUID id, @Valid @RequestBody IndicateurRequete demande) {
        service.ajouterIndicateur(id, demande.type(), demande.valeur());
    }
}
