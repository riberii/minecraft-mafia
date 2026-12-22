package dev.riberii.mafia;

import dev.riberii.mafia.command.MafiaCommand;
import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.game.CombatListener;
import dev.riberii.mafia.game.GameManager;
import dev.riberii.mafia.game.RevealManager;
import dev.riberii.mafia.game.SoundHelper;
import dev.riberii.mafia.ui.ChatGuard;
import dev.riberii.mafia.ui.CountdownDisplay;
import dev.riberii.mafia.ui.DoctorShieldMenu;
import dev.riberii.mafia.ui.ScoreboardAndTabManager;
import dev.riberii.mafia.ui.VitalSignsMenu;
import dev.riberii.mafia.ui.VoteMenu;
import dev.riberii.mafia.voice.SimpleVoiceChatBridge;
import dev.riberii.mafia.voice.VoiceBridge;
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
    private VoiceBridge voiceBridge = VoiceBridge.noop();

    @Override
    public void onEnable() {
        this.pluginConfig = new PluginConfig(this);
        SoundHelper sounds = new SoundHelper(pluginConfig);
        this.gameManager = new GameManager(this, pluginConfig, sounds);

        PluginManager pm = getServer().getPluginManager();

        CombatListener combatListener = new CombatListener(this, gameManager);
        RevealManager revealManager = new RevealManager(this, gameManager);
        DoctorShieldMenu shieldMenu = new DoctorShieldMenu(this, gameManager);
        VitalSignsMenu vitalsMenu = new VitalSignsMenu(gameManager);
        CountdownDisplay countdownDisplay = new CountdownDisplay(gameManager);
        VoteMenu voteMenu = new VoteMenu(this, gameManager);
        ChatGuard chatGuard = new ChatGuard(gameManager);
        ScoreboardAndTabManager scoreboardAndTab = new ScoreboardAndTabManager(this);

        gameManager.setRevealManager(revealManager);
        gameManager.addHook(revealManager);
        gameManager.addHook(countdownDisplay);
        gameManager.addHook(voteMenu);
        gameManager.addHook(scoreboardAndTab);

        pm.registerEvents(this, this);
        pm.registerEvents(combatListener, this);
        pm.registerEvents(revealManager, this);
        pm.registerEvents(shieldMenu, this);
        pm.registerEvents(vitalsMenu, this);
        pm.registerEvents(voteMenu, this);
        pm.registerEvents(chatGuard, this);

        MafiaCommand mafiaCommand = new MafiaCommand(pluginConfig, gameManager);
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
        if (gameManager != null) {
            gameManager.shutdown();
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
