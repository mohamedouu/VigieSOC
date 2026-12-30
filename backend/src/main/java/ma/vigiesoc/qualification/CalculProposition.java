package ma.vigiesoc.qualification;

import java.time.Clock;

import org.springframework.stereotype.Component;

import ma.vigiesoc.incident.Incident;
import ma.vigiesoc.incident.TechniqueMitre;
import ma.vigiesoc.incident.TechniqueMitreRepository;

/** Crée ou met à jour la proposition d'un incident (BF-26, BF-27). Appelé dans une action déjà autorisée. */
@Component
public class CalculProposition {

    private final PropositionQualificationRepository propositions;
    private final TechniqueMitreRepository techniques;
    private final Clock horloge;

    CalculProposition(PropositionQualificationRepository propositions, TechniqueMitreRepository techniques,
                      Clock horloge) {
        this.propositions = propositions;
        this.techniques = techniques;
        this.horloge = horloge;
    }

    public void calculer(Incident i) {
        MoteurQualification.Resultat resultat = MoteurQualification.calculer(new MoteurQualification.Reponses(
                i.getNatureDeclaree(), i.isFichiersChiffres(), i.getImpactFonctionnel(), i.getImpactInformation(),
                i.getRecuperabilite()));
        TechniqueMitre technique = resultat.technique() == null ? null
                : techniques.getReferenceById(resultat.technique());
        PropositionQualification proposition = propositions.findByIncidentId(i.getId())
                .orElseGet(() -> new PropositionQualification(i));
        proposition.remplir(resultat, technique, horloge.instant());
        propositions.save(proposition);
    }
}
