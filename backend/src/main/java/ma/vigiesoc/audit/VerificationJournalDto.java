package ma.vigiesoc.audit;

/** premiereLigneAlteree : absent (null) si le journal est intact. */
public record VerificationJournalDto(boolean intact, long lignesVerifiees, Long premiereLigneAlteree) {
}
