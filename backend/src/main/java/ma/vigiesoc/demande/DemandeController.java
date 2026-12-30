package ma.vigiesoc.demande;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.incident.ChampModifiable;
import ma.vigiesoc.incident.DeclarationRequete;

@RestController
@RequestMapping("/api/incidents/{id}/demandes")
class DemandeController {

    private final DemandeService service;

    DemandeController(DemandeService service) {
        this.service = service;
    }

    record DemandeRequete(@NotNull ChampModifiable champ,
                          @NotBlank @Size(max = DeclarationRequete.TEXTE_MAX) String nouvelleValeur,
                          @NotBlank @Size(max = 1000) String justification) {
    }

    record RefusRequete(@NotBlank @Size(max = 1000) String motif) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    void demander(@PathVariable UUID id, @Valid @RequestBody DemandeRequete demande) {
        service.demander(id, demande.champ(), demande.nouvelleValeur(), demande.justification());
    }

    @GetMapping
    List<DemandeDto> lister(@PathVariable UUID id) {
        return service.lister(id);
    }

    @PostMapping("/{demandeId}/acceptation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accepter(@PathVariable UUID id, @PathVariable UUID demandeId) {
        service.accepter(id, demandeId);
    }

    @PostMapping("/{demandeId}/refus")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void refuser(@PathVariable UUID id, @PathVariable UUID demandeId, @Valid @RequestBody RefusRequete demande) {
        service.refuser(id, demandeId, demande.motif());
    }
}
