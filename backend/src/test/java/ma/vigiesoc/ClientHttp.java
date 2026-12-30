package ma.vigiesoc;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Petit navigateur pour les tests par HTTP réel : garde les cookies et renvoie le jeton CSRF dans l'en-tête.
 * Écrit à la main, car un client standard n'enverrait pas de cookies « Secure » sur http://localhost.
 */
public class ClientHttp {

    private final HttpClient client = HttpClient.newHttpClient();
    private final String racine;
    private final Map<String, String> cookies = new TreeMap<>();
    private List<String> derniersCookies = List.of();

    public ClientHttp(int port) {
        this.racine = "http://localhost:" + port;
    }

    public HttpResponse<String> get(String adresse) {
        return envoyer(HttpRequest.newBuilder(URI.create(racine + adresse)).GET());
    }

    public HttpResponse<String> post(String adresse, String corps) {
        return envoyer(HttpRequest.newBuilder(URI.create(racine + adresse)).header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", cookies.getOrDefault("XSRF-TOKEN", ""))
                .POST(BodyPublishers.ofString(corps)));
    }

    public String cookie(String nom) {
        return cookies.get(nom);
    }

    /** En-tête Set-Cookie complet de la dernière réponse, avec ses attributs. */
    public String attributsDuCookie(String nom) {
        return derniersCookies.stream().filter(c -> c.startsWith(nom + "=")).findFirst().orElseThrow();
    }

    private HttpResponse<String> envoyer(HttpRequest.Builder requete) {
        if (!cookies.isEmpty()) {
            requete.header("Cookie", cookies.entrySet().stream().map(c -> c.getKey() + "=" + c.getValue())
                    .collect(Collectors.joining("; ")));
        }
        try {
            HttpResponse<String> reponse = client.send(requete.build(), BodyHandlers.ofString());
            derniersCookies = reponse.headers().allValues("Set-Cookie");
            for (String cookie : derniersCookies) {
                String[] paire = cookie.split(";", 2)[0].split("=", 2);
                if (paire[1].isEmpty()) {
                    cookies.remove(paire[0]);
                } else {
                    cookies.put(paire[0], paire[1]);
                }
            }
            return reponse;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
