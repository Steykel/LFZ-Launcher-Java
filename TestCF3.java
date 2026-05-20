import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStreamReader;
import java.io.BufferedReader;

public class TestCF3 {
    public static void main(String[] args) {
        try {
            String urlString = "https://api.modrinth.com/v2/search?query=sodium&limit=15";
            HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
            conn.setRequestProperty("Accept", "application/json");
            
            BufferedReader in = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            String inputLine;
            StringBuffer response = new StringBuffer();
            while ((inputLine = in.readLine()) != null) {
                response.append(inputLine);
            }
            in.close();
            
            String json = response.toString();
            String[] hits = json.split("\\{\"project_id\"");
            for (int i = 1; i < hits.length; i++) {
                String hit = hits[i];
                String title = extract(hit, "\"title\":\"");
                String iconUrl = extract(hit, "\"icon_url\":\"");
                System.out.println(title + " -> " + iconUrl);
            }
        } catch(Exception e) {
            e.printStackTrace();
        }
    }
    
    static String extract(String source, String prefix) {
        int idx = source.indexOf(prefix);
        if (idx == -1) return "null";
        int start = idx + prefix.length();
        int end = source.indexOf("\"", start);
        return source.substring(start, end);
    }
}
