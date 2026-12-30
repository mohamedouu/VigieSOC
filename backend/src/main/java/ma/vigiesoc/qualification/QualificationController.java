package ma.vigiesoc.qualification;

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
import jakarta.validation.constraints.NotNull;
import ma.vigiesoc.incident.Recuperabilite;

@RestController
@RequestMapping("/api/incidents/{id}")
class QualificationController {

    private final QualificationService service;

    QualificationController(QualificationService service) {
        this.service = service;
    }

    record RecalculRequete(@NotNull Recuperabilite recuperabilite) {
    }

    @GetMapping("/proposition")
    PropositionDto lireProposition(@PathVariable UUID id) {
        return service.lireProposition(id);
    }

    @PostMapping("/proposition/recalcul")
    PropositionDto recalculer(@PathVariable UUID id, @Valid @RequestBody RecalculRequete demande) {
        service.recalculer(id, demande.recuperabilite());
        return service.lireProposition(id);
    }

    @PostMapping("/qualification")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void qualifier(@PathVariable UUID id, @Valid @RequestBody QualificationRequete demande) {
        service.qualifier(id, demande);
    }
}
