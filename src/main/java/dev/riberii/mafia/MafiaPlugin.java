package dev.riberii.mafia;

import dev.riberii.mafia.command.MafiaCommand;
import dev.riberii.mafia.config.PluginConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class MafiaPlugin extends JavaPlugin {

    private PluginConfig pluginConfig;

    @Override
    public void onEnable() {
        this.pluginConfig = new PluginConfig(this);

        MafiaCommand mafiaCommand = new MafiaCommand(pluginConfig);
        PluginCommand mafia = getCommand("mafia");
        if (mafia != null) {
            mafia.setExecutor(mafiaCommand);
            mafia.setTabCompleter(mafiaCommand);
        }

        registerStub("vote", "No meeting vote is currently active.");
        registerStub("shield", "No game is currently running.");
        registerStub("vitals", "No game is currently running.");

        boolean hasVoiceChat = getServer().getPluginManager().isPluginEnabled("voicechat");
        getLogger().info("MinecraftMafia enabled (Simple Voice Chat detected: " + hasVoiceChat + ").");
    }

    @Override
    public void onDisable() {
        getLogger().info("MinecraftMafia disabled.");
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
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
