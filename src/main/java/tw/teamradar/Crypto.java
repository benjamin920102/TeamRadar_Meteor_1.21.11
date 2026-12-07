package tw.teamradar;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
/** Wire: version(1) | random IV(12) | ciphertext + GCM tag(16). Topic is authenticated. */
public final class Crypto {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SecretKeySpec key;
    private final byte[] aad;
    public Crypto(String secret, String topic) throws Exception {
        key = new SecretKeySpec(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)), "AES");
        aad = ("team-radar/v1:" + topic).getBytes(StandardCharsets.UTF_8);
    }
    public byte[] encrypt(byte[] plain) throws Exception {
        byte[] iv = new byte[12]; RANDOM.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv)); c.updateAAD(aad);
        byte[] encrypted = c.doFinal(plain);
        byte[] out = new byte[13 + encrypted.length]; out[0] = 1;
        System.arraycopy(iv, 0, out, 1, 12); System.arraycopy(encrypted, 0, out, 13, encrypted.length); return out;
    }
    public byte[] decrypt(byte[] packet) throws Exception {
        if (packet.length < 29 || packet.length > 65536 || packet[0] != 1) throw new IllegalArgumentException("Invalid packet");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Arrays.copyOfRange(packet, 1, 13))); c.updateAAD(aad);
        return c.doFinal(packet, 13, packet.length - 13);
    }
}
