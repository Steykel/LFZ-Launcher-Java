import java.net.HttpURLConnection;
import java.net.URL;

public class TestProxy {
    public static void main(String[] args) {
        try {
            String originalUrl = "https://cdn.modrinth.com/data/PxQSWIcD/a5ab5515213391934e18baaf487c87e4b24ebfa3_96.webp";
            String proxyUrl = "https://images.weserv.nl/?url=" + java.net.URLEncoder.encode(originalUrl, "UTF-8") + "&output=png";
            System.out.println(proxyUrl);
            HttpURLConnection conn = (HttpURLConnection) new URL(proxyUrl).openConnection();
            System.out.println("Response: " + conn.getResponseCode());
        } catch(Exception e) {
            e.printStackTrace();
        }
    }
}
