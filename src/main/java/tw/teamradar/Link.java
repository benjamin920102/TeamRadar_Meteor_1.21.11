package tw.teamradar;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
public final class Link implements AutoCloseable {
    private final AtomicReference<byte[]> outgoing = new AtomicReference<>();
    private final ArrayBlockingQueue<Wire.Batch> incoming = new ArrayBlockingQueue<>(256);
    private final Thread thread;
    private volatile boolean running = true;
    public volatile String status = "Connecting";
    public volatile long rejected;
    public Link(String uri, String user, String password, String topic, String secret) throws Exception {
        Crypto crypto = new Crypto(secret, topic);
        thread = new Thread(() -> {
            MqttClient client = null;
            try {
                client = new MqttClient(uri, MqttClient.generateClientId(), new MemoryPersistence());
                MqttConnectOptions opts = new MqttConnectOptions();
                opts.setHttpsHostnameVerificationEnabled(true);
                opts.setCleanSession(true); opts.setAutomaticReconnect(false); opts.setConnectionTimeout(5); opts.setKeepAliveInterval(15);
                if (!user.isEmpty()) opts.setUserName(user);
                if (!password.isEmpty()) opts.setPassword(password.toCharArray());
                client.setTimeToWait(5000);
                client.setCallback(new MqttCallback() {
                    public void connectionLost(Throwable cause) { status = "Disconnected"; }
                    public void deliveryComplete(IMqttDeliveryToken token) {}
                    public void messageArrived(String t, MqttMessage msg) {
                        if (!running || msg.isRetained() || !topic.equals(t)) return;
                        try { if (!incoming.offer(Wire.decode(crypto.decrypt(msg.getPayload())))) rejected++; }
                        catch (Exception e) { rejected++; }
                    }
                });
                long nextConnect = 0;
                while (running) {
                    try {
                        if (!client.isConnected()) {
                            if (System.currentTimeMillis() < nextConnect) { Thread.sleep(100); continue; }
                            nextConnect = System.currentTimeMillis() + 5000;
                            status = "Connecting"; client.connect(opts);
                            if (!running) break;
                            client.subscribe(topic, 0); status = "Connected";
                        }
                        byte[] data = outgoing.getAndSet(null);
                        if (data != null) client.publish(topic, crypto.encrypt(data), 0, false);
                        Thread.sleep(100);
                    } catch (InterruptedException e) { break; }
                    catch (Exception e) {
                        // No credentials, coordinates or broker exception text enter game logs.
                        status = "Connection error (check broker/login)";
                        try { if (client.isConnected()) client.disconnectForcibly(0, 0, false); } catch (Exception ignored) {}
                        nextConnect = System.currentTimeMillis() + 5000;
                    }
                }
            } catch (Exception e) { status = "Connection setup failed"; }
            finally {
                incoming.clear(); outgoing.set(null);
                if (client != null) {
                    try { client.disconnectForcibly(0, 0, false); } catch (Exception ignored) {}
                    try { client.close(true); } catch (Exception ignored) {}
                }
                status = "Stopped";
            }
        }, "team-radar-mqtt");
        thread.setDaemon(true); thread.start();
    }
    public void send(Wire.Batch b) { if (running) outgoing.set(Wire.encode(b)); }
    public Wire.Batch poll() { return incoming.poll(); }
    @Override public void close() { running = false; outgoing.set(null); incoming.clear(); thread.interrupt(); }
}
