import com.lfz.services.ModrinthService;
import com.lfz.services.ModrinthService.ModResult;
import java.util.List;

public class TestCF2 {
    public static void main(String[] args) {
        try {
            List<ModResult> results = ModrinthService.searchMods("sodium", "1.21.1", "fabric");
            for (ModResult r : results) {
                System.out.println(r.name + " -> " + r.iconUrl);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
