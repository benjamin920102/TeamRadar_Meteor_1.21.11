import tw.teamradar.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class ProtocolTest {
    interface Attempt { void run() throws Exception; }
    static void rejected(Attempt a) throws Exception { try { a.run(); } catch (Exception expected) { return; } throw new AssertionError("Should reject"); }
    static void check(boolean b) { if (!b) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        String secret="0123456789abcdef0123456789abcdef";
        Crypto a = new Crypto(secret,"team-radar/v1/test"), b = new Crypto(secret,"team-radar/v1/test");
        byte[] plain="private coordinates -123 65 456".getBytes(StandardCharsets.UTF_8);
        byte[] c=a.encrypt(plain); check(Arrays.equals(plain,b.decrypt(c)));
        check(!Arrays.equals(c,a.encrypt(plain)));
        rejected(() -> new Crypto("different-secret","team-radar/v1/test").decrypt(c));
        rejected(() -> new Crypto(secret,"other-topic").decrypt(c));
        byte[] corrupted=c.clone();corrupted[corrupted.length-1]^=1;rejected(()->b.decrypt(corrupted));
        rejected(()->b.decrypt(new byte[12])); rejected(()->b.decrypt(new byte[65537]));
        String id=UUID.randomUUID().toString();
        var batch=new Wire.Batch(1,id,UUID.randomUUID().toString(),1,System.currentTimeMillis(),"test-server","minecraft:overworld",List.of(new Wire.Target(UUID.randomUUID().toString(),"Enemy",-123,65,456,18)));
        check(Wire.decode(Wire.encode(batch)).equals(batch));
        rejected(()->Wire.decode("null".getBytes()));
        var bad=new Wire.Batch(1,id,UUID.randomUUID().toString(),1,0,"s","d",List.of(new Wire.Target(id,"Enemy",Double.NaN,65,0,20)));
        rejected(()->Wire.encode(bad));
        System.out.println("PASS: AES roundtrip, random IV, wrong key/topic, tamper, size limits, payload validation");
        if(args.length==0)return;
        String uri="tcp://127.0.0.1:"+args[0];
        try(Link sender=new Link(uri,"","","team-radar/v1/test",secret);
            Link receiver=new Link(uri,"","","team-radar/v1/test",secret);
            Link wrong=new Link(uri,"","","team-radar/v1/test","wrong-secret-0123456789")) {
            long deadline=System.currentTimeMillis()+12000;
            while(System.currentTimeMillis()<deadline && !(sender.status.equals("Connected")&&receiver.status.equals("Connected")&&wrong.status.equals("Connected")))Thread.sleep(50);
            check(sender.status.equals("Connected")&&receiver.status.equals("Connected")&&wrong.status.equals("Connected"));
            sender.send(batch); Wire.Batch got=null;
            while(System.currentTimeMillis()<deadline&&(got=receiver.poll())==null)Thread.sleep(20);
            check(batch.equals(got));Thread.sleep(200);check(wrong.poll()==null&&wrong.rejected>0);
            System.out.println("PASS: actual Paho MQTT CONNECT/SUBSCRIBE/PUBLISH; two clients decrypt; wrong secret rejects");
        }
    }
}
