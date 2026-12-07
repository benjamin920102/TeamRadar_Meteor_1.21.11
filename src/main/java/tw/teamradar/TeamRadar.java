package tw.teamradar;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.entity.player.PlayerEntity;
import java.net.URI;
import java.util.*;

public final class TeamRadar extends Module {
    private final SettingGroup connection = settings.createGroup("MQTT (re-enable after editing)");
    private final SettingGroup sharing = settings.createGroup("Sharing");
    private final Setting<String> broker = connection.add(new StringSetting.Builder().name("broker-uri").description("ssl://host:8883 or tcp://host:1883. TLS recommended.").defaultValue("ssl://localhost:8883").build());
    private final Setting<String> username = connection.add(new StringSetting.Builder().name("username").description("MQTT login name.").defaultValue("").build());
    private final Setting<String> password = connection.add(new StringSetting.Builder().name("password").description("MQTT password; stored in Meteor config.").defaultValue("").build());
    private final Setting<String> channel = connection.add(new StringSetting.Builder().name("team-channel").description("All teammates must match. Letters, numbers, _ and - only.").defaultValue("my-team").build());
    private final Setting<String> secret = connection.add(new StringSetting.Builder().name("shared-secret").description("SHA-256 derives AES-256-GCM key. Use a random 32+ character secret; minimum 16.").defaultValue("").build());
    private final Setting<String> serverScope = connection.add(new StringSetting.Builder().name("server-id").description("Blank: use server address. Set same unique ID for teammates using different aliases.").defaultValue("").build());
    private final Setting<Boolean> publish = sharing.add(new BoolSetting.Builder().name("publish-observations").description("Send observed non-friend players; disable for receive-only.").defaultValue(true).build());
    private final Setting<Boolean> visibleOnly = sharing.add(new BoolSetting.Builder().name("visible-only").description("Only share players the client can see.").defaultValue(true).build());
    private final Setting<String> teammates = sharing.add(new StringSetting.Builder().name("teammates").description("Comma-separated player names excluded, in addition to Meteor Friends.").defaultValue("").build());
    private final Setting<Integer> interval = sharing.add(new IntSetting.Builder().name("update-ticks").description("5 ticks ~250ms at 20 TPS.").defaultValue(5).min(2).sliderRange(2,40).build());
    private final Setting<Integer> ttl = sharing.add(new IntSetting.Builder().name("expire-seconds").description("Remove observations older than this.").defaultValue(10).min(2).max(60).sliderRange(2,60).build());
    private final Setting<Integer> range = sharing.add(new IntSetting.Builder().name("share-range").description("Maximum distance for local observations; cannot discover unloaded players.").defaultValue(256).min(8).max(2048).sliderRange(8,512).build());
    private record Seen(Wire.Target target, long time, long expires) {}
    private record Replay(long seq, long seen) {}
    private final Map<String, Seen> targets = new HashMap<>();
    private final Map<String, Replay> replay = new HashMap<>();
    private final XaeroBridge map = new XaeroBridge();
    private Link link;
    private String session, scopeOverride, worldKey = "";
    private long seq;
    private int ticks;
    private boolean mapReady;
    public TeamRadar() { super(TeamRadarAddon.CATEGORY, "team-radar", "Encrypted MQTT observations on Xaero maps. Re-enable after changing connection settings."); }
    @Override public void onActivate() {
        targets.clear(); replay.clear(); map.clear(); worldKey = ""; ticks = 0; seq = 0;
        try {
            URI uri = URI.create(broker.get().trim());
            if (!("ssl".equals(uri.getScheme()) || "tcp".equals(uri.getScheme())) || uri.getHost() == null || uri.getPort() < 1
                || uri.getPort() > 65535 || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || (uri.getPath()!=null && !uri.getPath().isEmpty())) throw new IllegalArgumentException();
            if (!channel.get().matches("[A-Za-z0-9_-]{1,64}") || secret.get().length() < 16 || serverScope.get().length() > 256)
                throw new IllegalArgumentException();
            scopeOverride = serverScope.get().trim(); session = UUID.randomUUID().toString();
            link = new Link(uri.toString(), username.get(), password.get(), "team-radar/v1/" + channel.get(), secret.get());
            info("MQTT started. Teammates need matching channel, secret and server-id. Connection edits require re-enable.");
        } catch (Exception e) { error("Invalid config: broker URI, channel or shared-secret (minimum 16 characters)."); toggle(); }
    }
    @Override public void onDeactivate() {
        if (link != null) { link.close(); link = null; }
        targets.clear(); replay.clear(); map.clear();
    }
    @EventHandler private void onLeft(GameLeftEvent e) { if (isActive()) toggle(); }
    private String scope() {
        if (!scopeOverride.isEmpty()) return scopeOverride;
        var entry = mc.getCurrentServerEntry();
        // Avoid merging unrelated single-player worlds.
        return entry == null ? "singleplayer:" + mc.player.getUuidAsString() : entry.address.toLowerCase(Locale.ROOT);
    }
    private boolean excluded(String name) {
        if (name.equalsIgnoreCase(mc.player.getGameProfile().name()) || Friends.get().get(name) != null) return true;
        for (String n : teammates.get().split(",")) if (n.trim().equalsIgnoreCase(name)) return true;
        return false;
    }
    @EventHandler private void onTick(TickEvent.Post e) {
        if (mc.world == null || mc.player == null || link == null) return;
        String server = scope(), dim = mc.world.getRegistryKey().getValue().toString();
        String key = server + "|" + dim;
        if (!key.equals(worldKey)) { targets.clear(); replay.clear(); map.clear(); worldKey = key; }
        long now = System.currentTimeMillis(), nano = System.nanoTime();
        for (int n=0; n<256; n++) {
            Wire.Batch b = link.poll(); if (b == null) break;
            if (!server.equals(b.server()) || !dim.equals(b.dim()) || b.sender().equals(mc.player.getUuidAsString())) continue;
            long age = now - b.time();
            if (age > ttl.get()*1000L || age < -5000) continue;
            String senderSession = b.sender()+":"+b.session();
            Replay r = replay.get(senderSession);
            if (r != null && b.seq() <= r.seq()) continue;
            if (replay.size() >= 1024 && r == null) continue;
            replay.put(senderSession,new Replay(b.seq(),nano));
            merge(b,now,nano);
        }
        replay.entrySet().removeIf(x -> nano - x.getValue().seen() > 120_000_000_000L);
        if (++ticks >= interval.get()) {
            ticks = 0;
            if (publish.get()) {
                List<Wire.Target> list = new ArrayList<>();
                for (PlayerEntity p : mc.world.getPlayers()) {
                    String name = p.getGameProfile().name();
                    if (p == mc.player || excluded(name) || !p.isAlive() || mc.player.distanceTo(p) > range.get()
                        || (visibleOnly.get() && !mc.player.canSee(p))) continue;
                    list.add(new Wire.Target(p.getUuidAsString(), name, p.getX(),p.getY(),p.getZ(),p.getHealth()));
                    if (list.size() >= 128) break;
                }
                Wire.Batch b = new Wire.Batch(1,mc.player.getUuidAsString(),session,++seq,now,server,dim,list);
                // Publish only. Local observations must never create local MQTT waypoints.
                link.send(b);
            }
        }
        targets.entrySet().removeIf(x -> nano >= x.getValue().expires() || now-x.getValue().time() > ttl.get()*1000L || excluded(x.getValue().target().name()));
        Map<String, Wire.Target> display = new HashMap<>();
        targets.forEach((id,s) -> display.put(id,s.target()));
        mapReady = map.sync(display, mc.world.getRegistryKey());
    }
    private void merge(Wire.Batch b, long now, long nano) {
        for (Wire.Target t : b.targets()) {
            if (excluded(t.name())) continue;
            Seen old = targets.get(t.id());
            if (old != null && old.time() > b.time()) continue;
            if (old == null && targets.size() >= 512) continue;
            long remaining = ttl.get()*1000L - Math.max(0,now-b.time());
            targets.put(t.id(),new Seen(t,b.time(),nano+remaining*1_000_000L));
        }
    }
    @Override public String getInfoString() { return link == null ? "Off" : link.status + " / " + targets.size() + " / rejected:" + link.rejected + (mapReady ? "" : " / Waiting for Xaero"); }
}
