package tw.teamradar;
import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.util.List;
public final class Wire {
    private static final Gson GSON = new Gson();
    public record Target(String id, String name, double x, double y, double z, float hp) {}
    public record Batch(int v, String sender, String session, long seq, long time, String server, String dim, List<Target> targets) {}
    public static byte[] encode(Batch b) { return GSON.toJson(b).getBytes(StandardCharsets.UTF_8); }
    public static Batch decode(byte[] bytes) {
        Batch b = GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), Batch.class);
        if (b == null || b.v != 1 || b.sender == null || b.sender.length() > 40 || b.session == null || b.session.length() > 40 || b.seq < 0
            || b.server == null || b.server.length() > 256 || b.dim == null || b.dim.length() > 128 || b.targets == null || b.targets.size() > 128)
            throw new IllegalArgumentException("Invalid batch");
        java.util.UUID.fromString(b.sender); java.util.UUID.fromString(b.session);
        for (Target t : b.targets) {
            if (t == null || t.id == null || t.name == null || !t.name.matches("[A-Za-z0-9_]{1,16}")
                || !Double.isFinite(t.x) || !Double.isFinite(t.y) || !Double.isFinite(t.z) || !Float.isFinite(t.hp)
                || Math.abs(t.x)>30000000 || Math.abs(t.z)>30000000 || Math.abs(t.y)>100000 || t.hp<0 || t.hp>10000)
                throw new IllegalArgumentException("Invalid target");
            java.util.UUID.fromString(t.id);
        }
        return b;
    }
}
