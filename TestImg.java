import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;

public class TestImg {
    public static void main(String[] args) {
        try {
            String urlString = "https://cdn.modrinth.com/data/AANobbMI/33ee18d79a2eaf98ab21cfb0365eb542fba5ba7e.png";
            HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
            System.out.println("Response with default User-Agent: " + conn.getResponseCode());

            HttpURLConnection conn2 = (HttpURLConnection) new URL(urlString).openConnection();
            conn2.setRequestProperty("User-Agent", "LFZ-Launcher/1.0");
            System.out.println("Response with custom User-Agent: " + conn2.getResponseCode());
        } catch(Exception e) {
            e.printStackTrace();
        }
    }
}
