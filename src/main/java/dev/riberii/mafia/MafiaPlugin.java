package dev.riberii.mafia;

import dev.riberii.mafia.command.MafiaCommand;
import dev.riberii.mafia.command.TpAliveCommand;
import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.game.CombatListener;
import dev.riberii.mafia.game.DimensionGuard;
import dev.riberii.mafia.game.GameManager;
import dev.riberii.mafia.game.HandbookManager;
import dev.riberii.mafia.game.ImpostorAbilityManager;
import dev.riberii.mafia.game.MeetingPlatformManager;
import dev.riberii.mafia.game.RevealManager;
import dev.riberii.mafia.game.ScatterChargeManager;
import dev.riberii.mafia.game.SoundHelper;
import dev.riberii.mafia.game.SpecialItemManager;
import dev.riberii.mafia.game.SupplyDropManager;
import dev.riberii.mafia.game.SuspendedOpsManager;
import dev.riberii.mafia.game.WorldGenManager;
import dev.riberii.mafia.ui.ChatGuard;
import dev.riberii.mafia.ui.CountdownDisplay;
import dev.riberii.mafia.ui.DoctorShieldMenu;
import dev.riberii.mafia.ui.ScoreboardAndTabManager;
import dev.riberii.mafia.ui.TrackerMenu;
import dev.riberii.mafia.ui.VitalSignsMenu;
import dev.riberii.mafia.ui.VoteMenu;
import dev.riberii.mafia.ui.VoteResultsMenu;
import dev.riberii.mafia.voice.SimpleVoiceChatBridge;
import dev.riberii.mafia.voice.VoiceBridge;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class MafiaPlugin extends JavaPlugin implements Listener {

    private PluginConfig pluginConfig;
    private GameManager gameManager;
    private SuspendedOpsManager suspendedOpsManager;
    private ImpostorAbilityManager impostorAbilities;
    private RevealManager revealManager;
    private SupplyDropManager supplyDropManager;
    private TrackerMenu trackerMenu;
    private VoiceBridge voiceBridge = VoiceBridge.noop();

    @Override
    public void onEnable() {
        this.pluginConfig = new PluginConfig(this);
        SoundHelper sounds = new SoundHelper(pluginConfig);
        MeetingPlatformManager platformManager = new MeetingPlatformManager();
        NamespacedKey detectiveBookKey = new NamespacedKey(this, "detective_book");
        SpecialItemManager specialItems = new SpecialItemManager(this, detectiveBookKey);

        this.gameManager = new GameManager(this, pluginConfig, sounds, platformManager, specialItems);
        this.suspendedOpsManager = new SuspendedOpsManager(this, gameManager);

        platformManager.setConfinementChecks(
                () -> gameManager.isPlatformConfinedActive(),
                player -> gameManager.isAliveParticipant(player.getUniqueId())
        );

        PluginManager pm = getServer().getPluginManager();

        CombatListener combatListener = new CombatListener(this, gameManager);
        this.revealManager = new RevealManager(this, gameManager, detectiveBookKey);
        this.impostorAbilities = new ImpostorAbilityManager(this, gameManager, specialItems, revealManager);
        this.supplyDropManager = new SupplyDropManager(this, gameManager);
        ScatterChargeManager scatterChargeManager = new ScatterChargeManager(this, gameManager, platformManager);
        DoctorShieldMenu shieldMenu = new DoctorShieldMenu(this, gameManager);
        VitalSignsMenu vitalsMenu = new VitalSignsMenu(gameManager);
        this.trackerMenu = new TrackerMenu(this, gameManager);
        CountdownDisplay countdownDisplay = new CountdownDisplay(gameManager);
        VoteMenu voteMenu = new VoteMenu(this, gameManager);
        VoteResultsMenu voteResultsMenu = new VoteResultsMenu(gameManager);
        ChatGuard chatGuard = new ChatGuard(gameManager);
        ScoreboardAndTabManager scoreboardAndTab = new ScoreboardAndTabManager(this);
        DimensionGuard dimensionGuard = new DimensionGuard(pluginConfig, gameManager);
        HandbookManager handbookManager = new HandbookManager(this, gameManager);
        WorldGenManager worldGenManager = new WorldGenManager(this, pluginConfig, gameManager, platformManager, handbookManager);

        combatListener.setImpostorAbilities(impostorAbilities);
        trackerMenu.setImpostorAbilities(impostorAbilities);
        gameManager.setImpostorAbilities(impostorAbilities);
        gameManager.setTrackerMenu(trackerMenu);

        specialItems.setMeetingBlockedCheck(() -> gameManager.getPhase().isMeeting());
        specialItems.setOnDoctorShieldUse(shieldMenu::openFor);
        specialItems.setOnScientistVitalsUse(vitalsMenu::openFor);
        specialItems.setOnTrackerUse(trackerMenu::openFor);
        specialItems.setOnBossCompassUse(impostorAbilities::tryCycleBossCompass);
        specialItems.setOnSneakyInvisUse(impostorAbilities::tryActivateSneakyInvis);
        specialItems.setOnLightsOutUse(impostorAbilities::tryActivateLightsOut);
        specialItems.setOnScatterChargeUse(scatterChargeManager::tryThrow);

        gameManager.setVoteResultsMenu(voteResultsMenu);
        gameManager.addHook(revealManager);
        gameManager.addHook(impostorAbilities);
        gameManager.addHook(supplyDropManager);
        gameManager.addHook(scatterChargeManager);
        gameManager.addHook(shieldMenu);
        gameManager.addHook(vitalsMenu);
        gameManager.addHook(trackerMenu);
        gameManager.addHook(countdownDisplay);
        gameManager.addHook(voteMenu);
        gameManager.addHook(scoreboardAndTab);
        gameManager.addHook(suspendedOpsManager);

        pm.registerEvents(this, this);
        pm.registerEvents(combatListener, this);
        pm.registerEvents(revealManager, this);
        pm.registerEvents(scatterChargeManager, this);
        pm.registerEvents(shieldMenu, this);
        pm.registerEvents(vitalsMenu, this);
        pm.registerEvents(trackerMenu, this);
        pm.registerEvents(voteMenu, this);
        pm.registerEvents(voteResultsMenu, this);
        pm.registerEvents(chatGuard, this);
        pm.registerEvents(platformManager, this);
        pm.registerEvents(specialItems, this);
        pm.registerEvents(dimensionGuard, this);
        pm.registerEvents(suspendedOpsManager, this);
        pm.registerEvents(handbookManager, this);
        pm.registerEvents(worldGenManager, this);

        MafiaCommand mafiaCommand = new MafiaCommand(pluginConfig, gameManager, worldGenManager);
        PluginCommand mafia = getCommand("mafia");
        if (mafia != null) {
            mafia.setExecutor(mafiaCommand);
            mafia.setTabCompleter(mafiaCommand);
        }

        PluginCommand shieldCmd = getCommand("shield");
        if (shieldCmd != null) shieldCmd.setExecutor(shieldMenu);

        PluginCommand vitalsCmd = getCommand("vitals");
        if (vitalsCmd != null) vitalsCmd.setExecutor(vitalsMenu);

        PluginCommand voteCmd = getCommand("vote");
        if (voteCmd != null) voteCmd.setExecutor(voteMenu);

        TpAliveCommand tpAliveCommand = new TpAliveCommand(gameManager);
        PluginCommand tpAliveCmd = getCommand("tpalive");
        if (tpAliveCmd != null) {
            tpAliveCmd.setExecutor(tpAliveCommand);
            tpAliveCmd.setTabCompleter(tpAliveCommand);
        }

        PluginCommand handbookCmd = getCommand("handbook");
        if (handbookCmd != null) handbookCmd.setExecutor(handbookManager);

        boolean hasVoiceChat = pm.isPluginEnabled("voicechat");
        if (hasVoiceChat) {
            this.voiceBridge = new SimpleVoiceChatBridge(this, gameManager);
        } else {
            this.voiceBridge = VoiceBridge.noop();
        }
        gameManager.addHook(voiceBridge);

        getLogger().info("MinecraftMafia enabled (Simple Voice Chat detected: " + hasVoiceChat + ").");
    }

    @Override
    public void onDisable() {
        if (supplyDropManager != null) {
            supplyDropManager.shutdown();
        }
        if (revealManager != null) {
            revealManager.shutdown();
        }
        if (trackerMenu != null) {
            trackerMenu.shutdown();
        }
        if (impostorAbilities != null) {
            impostorAbilities.shutdown();
        }
        if (gameManager != null) {
            gameManager.shutdown();
        }
        if (suspendedOpsManager != null) {
            suspendedOpsManager.restoreAll();
        }
        if (voiceBridge != null) {
            voiceBridge.shutdown();
        }
        getLogger().info("MinecraftMafia disabled.");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        gameManager.handleJoin(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        gameManager.handleQuit(event.getPlayer());
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public GameManager getGameManager() {
        return gameManager;
    }
}
