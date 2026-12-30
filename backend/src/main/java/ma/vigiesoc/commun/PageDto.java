package ma.vigiesoc.commun;

import java.util.List;

/** Une page de résultats ; la première page est la page 0. */
public record PageDto<T>(List<T> contenu, int page, int taille, long total) {
}
