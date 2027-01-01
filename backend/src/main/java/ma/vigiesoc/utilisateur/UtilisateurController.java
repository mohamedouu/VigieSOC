package ma.vigiesoc.utilisateur;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import ma.vigiesoc.commun.PageDto;

@RestController
@RequestMapping("/api/utilisateurs")
class UtilisateurController {

    private final UtilisateurService service;

    UtilisateurController(UtilisateurService service) {
        this.service = service;
    }

    @GetMapping
    PageDto<UtilisateurDto> lister(@RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return service.lister(page, taille);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CompteCreeDto creer(@Valid @RequestBody CreationCompteRequete demande) {
        return service.creer(demande);
    }

    @PatchMapping("/{id}")
    UtilisateurDto modifier(@PathVariable UUID id, @Valid @RequestBody ModificationCompteRequete demande) {
        return service.modifier(id, demande);
    }

    @PostMapping("/{id}/reinitialisation")
    @ResponseStatus(HttpStatus.CREATED)
    CompteReinitialiseDto reinitialiser(@PathVariable UUID id) {
        return service.reinitialiser(id);
    }
}
