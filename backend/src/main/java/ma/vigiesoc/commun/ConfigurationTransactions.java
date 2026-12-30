package ma.vigiesoc.commun;

import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * La transaction s'ouvre AVANT le contrôle d'accès (@PreAuthorize) : la décision et l'action portent sur la même
 * version de l'incident. Si quelqu'un le modifie entre les deux, le verrou optimiste refuse l'écriture (409).
 */
@Configuration
@EnableTransactionManagement(proxyTargetClass = true, order = 0)
class ConfigurationTransactions {
}
