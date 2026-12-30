package ma.vigiesoc.commun;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Affiche un message court à la place d'une trace technique. */
class DemarrageRefuseAnalyzer extends AbstractFailureAnalyzer<DemarrageRefuseException> {

    @Override
    protected FailureAnalysis analyze(Throwable racine, DemarrageRefuseException cause) {
        return new FailureAnalysis("Démarrage refusé : " + cause.getMessage(),
                "Vérifiez les variables d'environnement (voir .env.example et README.md).", cause);
    }
}
