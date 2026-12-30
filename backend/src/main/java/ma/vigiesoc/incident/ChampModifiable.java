package ma.vigiesoc.incident;

import java.util.function.Function;

import ma.vigiesoc.commun.DonneeInvalideException;

/** RG-11 : les seules informations qu'un déclarant peut demander à corriger, celles qu'il a fournies. */
public enum ChampModifiable {
    TITRE("du titre", Incident::getTitre),
    DESCRIPTION("de la description", Incident::getDescription),
    NATURE_DECLAREE("de la nature de l'incident", i -> nom(i.getNatureDeclaree())),
    ELEMENTS_TECHNIQUES("des éléments techniques", Incident::getElementsTechniques),
    IMPACT_FONCTIONNEL("de l'impact sur le travail", i -> nom(i.getImpactFonctionnel())),
    IMPACT_INFORMATION("de l'impact sur les données", i -> nom(i.getImpactInformation()));

    private final String complement;
    private final Function<Incident, String> lecture;

    ChampModifiable(String complement, Function<Incident, String> lecture) {
        this.complement = complement;
        this.lecture = lecture;
    }

    /** Pour écrire « a demandé une modification de la description ». */
    public String getComplement() {
        return complement;
    }

    public String lireDans(Incident incident) {
        return lecture.apply(incident);
    }

    /** Une réponse à une question (liste de valeurs), et non un texte libre. */
    public boolean estUneReponse() {
        return this == NATURE_DECLAREE || this == IMPACT_FONCTIONNEL || this == IMPACT_INFORMATION;
    }

    /** Mêmes règles que la déclaration (ES-06). */
    public void verifier(String valeur) {
        boolean valable = switch (this) {
            case TITRE -> valeur.length() <= DeclarationRequete.TITRE_MAX && valeur.matches(DeclarationRequete.UNE_LIGNE);
            case DESCRIPTION, ELEMENTS_TECHNIQUES -> valeur.length() <= DeclarationRequete.TEXTE_MAX;
            case NATURE_DECLAREE -> existe(CategorieEnisa.class, valeur) && !valeur.equals(CategorieEnisa.TEST.name());
            case IMPACT_FONCTIONNEL -> existe(ImpactFonctionnel.class, valeur);
            case IMPACT_INFORMATION -> existe(ImpactInformation.class, valeur);
        };
        if (!valable) {
            throw new DonneeInvalideException("La nouvelle valeur n'est pas valable pour ce champ.");
        }
    }

    private static <E extends Enum<E>> boolean existe(Class<E> liste, String valeur) {
        for (E element : liste.getEnumConstants()) {
            if (element.name().equals(valeur)) {
                return true;
            }
        }
        return false;
    }

    private static String nom(Enum<?> valeur) {
        return valeur == null ? null : valeur.name();
    }
}
