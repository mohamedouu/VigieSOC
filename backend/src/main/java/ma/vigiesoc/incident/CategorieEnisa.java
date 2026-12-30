package ma.vigiesoc.incident;

/** Les 11 classes de la taxonomie ENISA. */
public enum CategorieEnisa {
    ABUSIVE_CONTENT, MALICIOUS_CODE, INFORMATION_GATHERING, INTRUSION_ATTEMPTS, INTRUSIONS, AVAILABILITY,
    INFORMATION_CONTENT_SECURITY, FRAUD, VULNERABLE, OTHER,
    /** Exercice : choisie seulement par le SOC. */
    TEST
}
