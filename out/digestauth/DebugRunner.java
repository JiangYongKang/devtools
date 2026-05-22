import com.devtools.digestauth.*;
import com.devtools.digestauth.test.*;
public class DebugRunner {
    public static void main(String[] args) {
        DigestAuthService s = new DigestAuthService();
        try {
            DigestAuthApiRequest req = new DigestAuthApiRequest(
                "Digest realm=\"r\",nonce=\"n1\"",
                "GET", "/", "u", "p", "auth", null, "00000001", "c", "MD5", null);
            DigestAuthService.ComputeResult r = s.compute(req);
            System.out.println("OK: " + r.responseDigest());
        } catch (Exception e) {
            System.out.println("ERR: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            e.printStackTrace();
        }
    }
}
