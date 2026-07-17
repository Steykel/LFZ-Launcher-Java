import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class TestAuth {
    public static void main(String[] args) throws Exception {
        HttpClient http = HttpClient.newHttpClient();
        String body = "client_id=00000000402b5328&scope=service%3A%3Auser.auth.xboxlive.com%3A%3AMBI_SSL&response_type=device_code";
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://login.live.com/oauth20_connect.srf"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        System.out.println("Live.com response:");
        System.out.println(resp.body());
    }
}
