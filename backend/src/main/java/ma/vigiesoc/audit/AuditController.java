package ma.vigiesoc.audit;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.vigiesoc.commun.PageDto;
import ma.vigiesoc.incident.DeclarationRequete;

@RestController
@RequestMapping("/api/audit")
class AuditController {

    private final AuditService service;

    AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    PageDto<EvenementAudit> lister(@RequestParam(required = false) ActionAudit action,
                                   @RequestParam(required = false) ResultatAudit resultat,
                                   @RequestParam(required = false) @Size(max = 50)
                                   @Pattern(regexp = DeclarationRequete.UNE_LIGNE) String acteur,
                                   @RequestParam(required = false) Instant debut,
                                   @RequestParam(required = false) Instant fin,
                                   @RequestParam(defaultValue = "0") @Min(0) @Max(1_000_000) int page,
                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int taille) {
        return service.lister(action, resultat, acteur, debut, fin, page, taille);
    }

    @PostMapping("/verification")
    VerificationJournalDto verifier() {
        return service.verifier();
    }
}
