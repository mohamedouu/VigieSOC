package ma.vigiesoc.commun;

import org.springframework.stereotype.Component;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** À placer sur un attribut d'entité : chiffré à l'écriture en base, déchiffré à la lecture. */
@Component
@Converter
public class ChampChiffre implements AttributeConverter<String, String> {

    private final ChiffreurChamps chiffreur;

    ChampChiffre(ChiffreurChamps chiffreur) {
        this.chiffreur = chiffreur;
    }

    @Override
    public String convertToDatabaseColumn(String clair) {
        return clair == null ? null : chiffreur.chiffrer(clair);
    }

    @Override
    public String convertToEntityAttribute(String enregistre) {
        return enregistre == null ? null : chiffreur.dechiffrer(enregistre);
    }
}
