package ma.vigiesoc.qualification;

import java.time.Instant;
import java.util.List;

import ma.vigiesoc.commun.NiveauClassification;
import ma.vigiesoc.incident.CategorieEnisa;
import ma.vigiesoc.incident.Gravite;
import ma.vigiesoc.incident.PersonneDto;
import ma.vigiesoc.incident.TechniqueDto;

/** Proposition avec les règles qui l'expliquent, et les techniques que l'analyste peut choisir. */
public record PropositionDto(CategorieEnisa categorie, Gravite gravite, NiveauClassification classification,
                             TechniqueDto technique, List<RegleDto> regles, StatutProposition statut,
                             String justificationCorrection, Instant dateCalcul, Instant dateDecision,
                             PersonneDto validePar, List<TechniqueDto> techniquesPossibles) {

    public record RegleDto(String code, String explication) {
    }

    static PropositionDto de(PropositionQualification p, List<TechniqueDto> techniquesPossibles) {
        return new PropositionDto(p.getCategorie(), p.getGravite(), p.getClassification(),
                TechniqueDto.de(p.getTechnique()),
                p.getRegles().stream().map(code -> new RegleDto(code, MoteurQualification.explication(code))).toList(),
                p.getStatut(), p.getJustificationCorrection(), p.getDateCalcul(), p.getDateDecision(),
                PersonneDto.de(p.getValidePar()), techniquesPossibles);
    }
}
