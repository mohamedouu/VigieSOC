package ma.vigiesoc.acces;

import ma.vigiesoc.audit.ActionAudit;

/**
 * Refus décidé par une règle ABAC. Le refus est inscrit dans le journal d'audit par le gestionnaire d'erreurs.
 * Si l'objet n'est pas lisible par l'utilisateur, la réponse est 404 : son existence n'est pas révélée.
 */
public class AccesRefuseException extends RuntimeException {

    private final transient ActionAudit action;
    private final String ressource;
    private final String regle;
    private final boolean lisible;

    AccesRefuseException(ActionAudit action, String ressource, String regle, boolean lisible) {
        super(action + " refusé sur " + ressource + " : " + regle);
        this.action = action;
        this.ressource = ressource;
        this.regle = regle;
        this.lisible = lisible;
    }

    public ActionAudit getAction() {
        return action;
    }

    public String getRessource() {
        return ressource;
    }

    public String getRegle() {
        return regle;
    }

    public boolean isLisible() {
        return lisible;
    }
}
