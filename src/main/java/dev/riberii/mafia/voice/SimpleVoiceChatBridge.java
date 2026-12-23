package dev.riberii.mafia.voice;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.CreateGroupEvent;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.JoinGroupEvent;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerConnectedEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.game.GameManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;

/**
 * Simple Voice Chat integration (soft dependency — loaded only when 'voicechat' plugin is enabled).
 *
 * Rules enforced:
 * - GRACE / SURVIVAL: Living players use normal proximity; spectators are in a NORMAL group
 *   (hear each other + nearby living; living never hear spectators).
 * - DISCUSSION: Living players are in an ISOLATED "Discussion" group (table-wide);
 *   spectators are in an ISOLATED "Spectators" group and receive forwarded static audio from living speakers.
 * - VOTE: Living players' microphones are muted; spectators remain in their group.
 * - Defense-in-depth sound packet filtering guarantees living players never hear spectators.
 * - Full cleanup on stop/shutdown so no player is left muted or stuck in a group.
 */
public final class SimpleVoiceChatBridge implements VoiceBridge, VoicechatPlugin {

    private static final String PLUGIN_ID = "minecraft_mafia";

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private VoicechatServerApi serverApi;

    private Group discussionGroup;
    private Group spectatorNormalGroup;
    private Group spectatorIsolatedGroup;

    public SimpleVoiceChatBridge(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        BukkitVoicechatService service = plugin.getServer().getServicesManager().load(BukkitVoicechatService.class);
        if (service != null) {
            service.registerPlugin(this);
            plugin.getLogger().info("Registered Simple Voice Chat plugin bridge.");
        } else {
            plugin.getLogger().warning("Simple Voice Chat service not found; voice rules inactive.");
        }
    }

    @Override
    public String getPluginId() {
        return PLUGIN_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, this::onServerStarted);
        registration.registerEvent(PlayerConnectedEvent.class, this::onVoiceConnected);
        registration.registerEvent(CreateGroupEvent.class, this::onCreateGroup);
        registration.registerEvent(JoinGroupEvent.class, this::onJoinGroup);
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophonePacket);
        registration.registerEvent(EntitySoundPacketEvent.class, this::onSoundPacket);
        registration.registerEvent(LocationalSoundPacketEvent.class, this::onSoundPacket);
        registration.registerEvent(StaticSoundPacketEvent.class, this::onSoundPacket);
    }

    private void onServerStarted(VoicechatServerStartedEvent event) {
        this.serverApi = event.getVoicechat();
        if (gameManager.getPhase().isActive()) {
            ensureGroups();
            syncAllPlayers();
        }
    }

    private void onVoiceConnected(PlayerConnectedEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        VoicechatConnection conn = event.getConnection();
        if (conn == null) return;
        syncPlayer(conn.getPlayer().getUuid());
    }

    private void onCreateGroup(CreateGroupEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        if (event.getConnection() != null) {
            // Prevent players from creating side groups to bypass isolation during a game
            event.cancel();
        }
    }

    private void onJoinGroup(JoinGroupEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        VoicechatConnection conn = event.getConnection();
        if (conn == null) return;
        Group target = event.getGroup();
        Group allowed = expectedGroupFor(conn.getPlayer().getUuid());
        if (target == null || allowed == null || !target.getId().equals(allowed.getId())) {
            event.cancel();
        }
    }

    private void onMicrophonePacket(MicrophonePacketEvent event) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive() || serverApi == null) return;

        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null) return;
        UUID senderUuid = sender.getPlayer().getUuid();

        if (gameManager.isSpectator(senderUuid)) {
            return; // Spectators talk freely inside their group
        }

        // Living participant speaking:
        if (phase == GamePhase.VOTE && !gameManager.isVoteVoiceEnabled()) {
            // Living players are muted during voting only when votevoice is OFF
            event.cancel();
            return;
        }

        if (phase == GamePhase.DISCUSSION || (phase.isMeeting() && gameManager.isVoteVoiceEnabled())) {
            // Living players are in ISOLATED discussion group; forward their audio to spectators
            // so spectators can hear the full table discussion while staying unheard by the living.
            StaticSoundPacket staticPacket = event.getPacket().staticSoundPacketBuilder().build();
            for (Player player : Bukkit.getOnlinePlayers()) {
                UUID uuid = player.getUniqueId();
                if (!gameManager.isSpectator(uuid)) continue;
                VoicechatConnection specConn = serverApi.getConnectionOf(uuid);
                if (specConn != null && specConn.isConnected()) {
                    serverApi.sendStaticSoundPacketTo(specConn, staticPacket);
                }
            }
        }
    }

    private void onSoundPacket(SoundPacketEvent<?> event) {
        if (!gameManager.getPhase().isActive()) return;
        VoicechatConnection sender = event.getSenderConnection();
        VoicechatConnection receiver = event.getReceiverConnection();
        if (sender == null || receiver == null) return;

        UUID senderUuid = sender.getPlayer().getUuid();
        UUID receiverUuid = receiver.getPlayer().getUuid();

        // Living players must NEVER hear spectators
        if (gameManager.isAliveParticipant(receiverUuid) && gameManager.isSpectator(senderUuid)) {
            event.cancel();
        }
    }

    // --- GameHooks lifecycle ---

    @Override
    public void onGameStarted() {
        ensureGroups();
        syncAllPlayers();
    }

    @Override
    public void onPhaseChanged(GamePhase oldPhase, GamePhase newPhase) {
        if (!newPhase.isActive()) return;
        ensureGroups();
        syncAllPlayers();
    }

    @Override
    public void onPlayerEliminated(PlayerRecord record) {
        if (gameManager.getPhase().isActive()) {
            syncPlayer(record.getUuid());
        }
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        if (gameManager.getPhase().isActive()) {
            syncPlayer(player.getUniqueId());
        }
    }

    @Override
    public void onGameStopped() {
        cleanupGroups();
    }

    @Override
    public void shutdown() {
        cleanupGroups();
    }

    // --- Internal group management ---

    private void ensureGroups() {
        if (serverApi == null) return;
        if (discussionGroup == null) {
            discussionGroup = serverApi.groupBuilder()
                    .setName("Mafia Discussion")
                    .setPersistent(true)
                    .setHidden(true)
                    .setType(Group.Type.ISOLATED)
                    .build();
        }
        if (spectatorNormalGroup == null) {
            spectatorNormalGroup = serverApi.groupBuilder()
                    .setName("Mafia Spectators")
                    .setPersistent(true)
                    .setHidden(true)
                    .setType(Group.Type.NORMAL)
                    .build();
        }
        if (spectatorIsolatedGroup == null) {
            spectatorIsolatedGroup = serverApi.groupBuilder()
                    .setName("Mafia Spectators (Meeting)")
                    .setPersistent(true)
                    .setHidden(true)
                    .setType(Group.Type.ISOLATED)
                    .build();
        }
    }

    private Group expectedGroupFor(UUID uuid) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return null;

        boolean spectator = gameManager.isSpectator(uuid);
        if (phase == GamePhase.DISCUSSION) {
            return spectator ? spectatorIsolatedGroup : discussionGroup;
        }
        if (phase == GamePhase.VOTE || phase == GamePhase.TALLY) {
            if (spectator) return spectatorIsolatedGroup;
            return gameManager.isVoteVoiceEnabled() ? discussionGroup : null;
        }
        // GRACE / SURVIVAL: living use normal proximity (null group); spectators use NORMAL group
        return spectator ? spectatorNormalGroup : null;
    }

    private void syncAllPlayers() {
        if (serverApi == null) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            syncPlayer(player.getUniqueId());
        }
    }

    private void syncPlayer(UUID uuid) {
        if (serverApi == null) return;
        VoicechatConnection conn = serverApi.getConnectionOf(uuid);
        if (conn == null) return;
        Group desired = expectedGroupFor(uuid);
        conn.setGroup(desired);
    }

    private void cleanupGroups() {
        if (serverApi == null) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            VoicechatConnection conn = serverApi.getConnectionOf(player.getUniqueId());
            if (conn != null) {
                conn.setGroup(null);
            }
        }
        if (discussionGroup != null) {
            serverApi.removeGroup(discussionGroup.getId());
            discussionGroup = null;
        }
        if (spectatorNormalGroup != null) {
            serverApi.removeGroup(spectatorNormalGroup.getId());
            spectatorNormalGroup = null;
        }
        if (spectatorIsolatedGroup != null) {
            serverApi.removeGroup(spectatorIsolatedGroup.getId());
            spectatorIsolatedGroup = null;
        }
    }
}
