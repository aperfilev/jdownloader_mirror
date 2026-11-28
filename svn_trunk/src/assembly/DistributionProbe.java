import java.security.Security;

import javax.crypto.Cipher;

public class DistributionProbe {
    public static void main(String[] args) throws Exception {
        Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
        Cipher.getInstance("AES", "BC");
        Class.forName("org.jdownloader.captcha.v2.solver.lmstudio.LMStudioSolver", false, DistributionProbe.class.getClassLoader());
        Class.forName("jd.nutils.SimpleFTP", false, DistributionProbe.class.getClassLoader());
    }
}
