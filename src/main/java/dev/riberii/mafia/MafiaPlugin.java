package dev.riberii.mafia;

import dev.riberii.mafia.command.MafiaCommand;
import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.game.CombatListener;
import dev.riberii.mafia.game.GameManager;
import dev.riberii.mafia.game.RevealManager;
import dev.riberii.mafia.game.SoundHelper;
import dev.riberii.mafia.ui.CountdownDisplay;
import dev.riberii.mafia.ui.DoctorShieldMenu;
import dev.riberii.mafia.ui.VitalSignsMenu;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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

        gameManager.setRevealManager(revealManager);
        gameManager.addHook(revealManager);
        gameManager.addHook(countdownDisplay);

        pm.registerEvents(this, this);
        pm.registerEvents(combatListener, this);
        pm.registerEvents(revealManager, this);
        pm.registerEvents(shieldMenu, this);
        pm.registerEvents(vitalsMenu, this);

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

        registerStub("vote", "No meeting vote is currently active.");

        boolean hasVoiceChat = pm.isPluginEnabled("voicechat");
        getLogger().info("MinecraftMafia enabled (Simple Voice Chat detected: " + hasVoiceChat + ").");
    }

    @Override
    public void onDisable() {
        if (gameManager != null) {
            gameManager.shutdown();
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

    private void registerStub(String name, String message) {
        PluginCommand cmd = getCommand(name);
        if (cmd != null) {
            cmd.setExecutor((sender, command, label, args) -> {
                sender.sendMessage(Component.text(message, NamedTextColor.RED));
                return true;
            });
        }
    }
}
