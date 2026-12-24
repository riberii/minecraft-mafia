package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.Role;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerEditBookEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Creates and protects role special items:
 * - Slot index 5 (6th hotbar slot): Scatter Charge (FIRE_CHARGE) for every impostor type
 * - Slot index 6 (7th hotbar slot): Mafia Boss Compass (COMPASS) or Sneaky Invisibility (PHANTOM_MEMBRANE)
 * - Slot index 7 (8th hotbar slot): Role Handbook (WRITTEN_BOOK) — stays readable during meetings
 * - Slot index 8 (9th hotbar slot): Detective Notebook (WRITABLE_BOOK), Doctor Protector (STICK),
 *   Scientist Vital Signs (CLOCK), Tracker (RECOVERY_COMPASS), or Lights Out (ECHO_SHARD) for Saboteur only
 *
 * Rules:
 * - Cannot be dropped (returns to empty slot; if full, swaps into a non-hotbar slot and drops that item).
 * - Cannot be stored in containers, item frames, or armor stands.
 * - Detective notebook cannot be signed.
 * - Vanish on death and never drop.
 * - All role items EXCEPT the plain Role Handbook are blocked during meetings with clear messages.
 */
public final class SpecialItemManager implements Listener {

    public static final int HOTBAR_SLOT_6 = 5;
    public static final int HOTBAR_SLOT_7 = 6;
    public static final int HOTBAR_SLOT_8 = 7;
    public static final int HOTBAR_SLOT_9 = 8;

    public static final String TYPE_DETECTIVE_BOOK = "detective_book";
    public static final String TYPE_DOCTOR_SHIELD = "doctor_shield";
    public static final String TYPE_SCIENTIST_VITALS = "scientist_vitals";
    public static final String TYPE_TRACKER = "tracker";
    public static final String TYPE_ROLE_HANDBOOK = "role_handbook";
    public static final String TYPE_BOSS_COMPASS = "boss_compass";
    public static final String TYPE_SNEAKY_INVIS = "sneaky_invis";
    public static final String TYPE_LIGHTS_OUT = "lights_out";
    public static final String TYPE_SCATTER_CHARGE = "scatter_charge";

    private final JavaPlugin plugin;
    private final NamespacedKey specialKey;
    private final NamespacedKey bookKey;
    private Consumer<Player> onDoctorShieldUse = p -> {};
    private Consumer<Player> onScientistVitalsUse = p -> {};
    private Consumer<Player> onTrackerUse = p -> {};
    private Consumer<Player> onBossCompassUse = p -> {};
    private Consumer<Player> onSneakyInvisUse = p -> {};
    private Consumer<Player> onLightsOutUse = p -> {};
    private Consumer<Player> onScatterChargeUse = p -> {};
    private BooleanSupplier meetingBlockedCheck = () -> false;

    private final Map<UUID, Long> lastCompassClickMs = new HashMap<>();
    private final Map<UUID, Long> lastMeetingMsgMs = new HashMap<>();

    public SpecialItemManager(JavaPlugin plugin, NamespacedKey detectiveBookKey) {
        this.plugin = plugin;
        this.specialKey = new NamespacedKey(plugin, "special_item");
        this.bookKey = detectiveBookKey;
    }

    public void setOnDoctorShieldUse(Consumer<Player> callback) {
        this.onDoctorShieldUse = callback != null ? callback : p -> {};
    }

    public void setOnScientistVitalsUse(Consumer<Player> callback) {
        this.onScientistVitalsUse = callback != null ? callback : p -> {};
    }

    public void setOnTrackerUse(Consumer<Player> callback) {
        this.onTrackerUse = callback != null ? callback : p -> {};
    }

    public void setOnBossCompassUse(Consumer<Player> callback) {
        this.onBossCompassUse = callback != null ? callback : p -> {};
    }

    public void setOnSneakyInvisUse(Consumer<Player> callback) {
        this.onSneakyInvisUse = callback != null ? callback : p -> {};
    }

    public void setOnLightsOutUse(Consumer<Player> callback) {
        this.onLightsOutUse = callback != null ? callback : p -> {};
    }

    public void setOnScatterChargeUse(Consumer<Player> callback) {
        this.onScatterChargeUse = callback != null ? callback : p -> {};
    }

    public void setMeetingBlockedCheck(BooleanSupplier check) {
        this.meetingBlockedCheck = check != null ? check : () -> false;
    }

    public String getSpecialType(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(specialKey, PersistentDataType.STRING);
    }

    public boolean isSpecialItem(ItemStack item) {
        return getSpecialType(item) != null;
    }

    public ItemStack createDetectiveBook(int reveals) {
        ItemStack book = new ItemStack(Material.WRITABLE_BOOK);
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.displayName(Component.text("Detective Notebook", NamedTextColor.AQUA, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Right-click a living player to reveal their role.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Reveals remaining: " + reveals, NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_DETECTIVE_BOOK);
            meta.getPersistentDataContainer().set(bookKey, PersistentDataType.BYTE, (byte) 1);
            book.setItemMeta(meta);
        }
        return book;
    }

    /** Doctor protector item changed to STICK per user request. */
    public ItemStack createDoctorShieldItem() {
        ItemStack item = new ItemStack(Material.STICK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Doctor Protector", NamedTextColor.GREEN, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click to open the shield menu (/shield).", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_DOCTOR_SHIELD);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createScatterChargeItem(long personalCooldownSeconds) {
        ItemStack item = new ItemStack(Material.FIRE_CHARGE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Scatter Charge", NamedTextColor.GOLD, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click to throw and launch nearby innocents outward.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("No damage | Slowness 4s | CD: " + GameManager.formatDuration(personalCooldownSeconds) + " (team 30s)", NamedTextColor.YELLOW)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_SCATTER_CHARGE);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createScientistVitalsItem() {
        ItemStack item = new ItemStack(Material.CLOCK);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Vital Signs", NamedTextColor.DARK_AQUA, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click to open vital signs (/vitals).", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_SCIENTIST_VITALS);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createTrackerItem(long durationSeconds, long cooldownSeconds) {
        ItemStack item = new ItemStack(Material.RECOVERY_COMPASS);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Tracker", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click to track a living player's live coords.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Duration: " + durationSeconds + "s | Cooldown: " + cooldownSeconds + "s", NamedTextColor.LIGHT_PURPLE)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Warns the target when tracking starts.", NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_TRACKER);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createBossCompass(World world) {
        ItemStack item = new ItemStack(Material.COMPASS);
        if (item.getItemMeta() instanceof CompassMeta meta) {
            meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_BOSS_COMPASS);
            applyBrokenCompassState(meta, world, false);
            item.setItemMeta(meta);
        }
        return item;
    }

    public void updateBossCompass(ItemStack item, Location targetLocation, World fallbackWorld) {
        updateBossCompass(item, targetLocation, fallbackWorld, false);
    }

    public void updateBossCompass(ItemStack item, Location targetLocation, World fallbackWorld, boolean meetingMode) {
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) return;
        if (!(item.getItemMeta() instanceof CompassMeta meta)) return;
        if (meetingMode) {
            applyBrokenCompassState(meta, fallbackWorld, true);
        } else if (targetLocation != null && targetLocation.getWorld() != null) {
            meta.displayName(Component.text("Boss Compass", NamedTextColor.DARK_RED, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Points toward a living impostor.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Right-click to cycle targets.", NamedTextColor.DARK_GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            meta.setLodestone(targetLocation.clone());
            meta.setLodestoneTracked(false);
        } else {
            applyBrokenCompassState(meta, fallbackWorld, false);
        }
        item.setItemMeta(meta);
    }

    private void applyBrokenCompassState(CompassMeta meta, World world, boolean meetingMode) {
        if (meetingMode) {
            meta.displayName(Component.text("Boss Compass (Offline)", NamedTextColor.GRAY, TextDecoration.ITALIC)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Offline until the meeting ends.", NamedTextColor.DARK_GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));
        } else {
            meta.displayName(Component.text("Broken Compass", NamedTextColor.GRAY, TextDecoration.ITALIC)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("No other living impostor nearby in this world.", NamedTextColor.DARK_GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));
        }
        if (world != null) {
            // Tracked lodestone pointing to a non-lodestone block causes the needle to spin wildly
            meta.setLodestone(new Location(world, 0.0, world.getMinHeight(), 0.0));
            meta.setLodestoneTracked(true);
        }
    }

    public ItemStack createSneakyInvisItem(long durationSeconds, long cooldownSeconds) {
        ItemStack item = new ItemStack(Material.PHANTOM_MEMBRANE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Shadow Cloak", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click during survival to vanish.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Duration: " + durationSeconds + "s | Cooldown: " + cooldownSeconds + "s", NamedTextColor.LIGHT_PURPLE)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("Ends immediately if you enter combat.", NamedTextColor.DARK_GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_SNEAKY_INVIS);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createLightsOutItem(long durationSeconds) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Lights Out", NamedTextColor.DARK_GRAY, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click during survival to blind", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("all living innocents for " + durationSeconds + "s.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false),
                Component.text("ONE use per game (Saboteur only)!", NamedTextColor.RED)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_LIGHTS_OUT);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createRoleHandbook(Role role, GameSettings s, int totalPlayers) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.setTitle(role.getDisplayName() + " Guide");
            meta.setAuthor("Minecraft Mafia");
            meta.displayName(Component.text(role.getDisplayName() + " Handbook", roleColor(role), TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Your private role guide & this game's settings.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Cannot be dropped or shared.", NamedTextColor.DARK_GRAY)
                            .decoration(TextDecoration.ITALIC, false)
            ));

            String cdText = s.killerCooldownSeconds() <= 0
                    ? "No cooldown"
                    : GameManager.formatDuration(s.killerCooldownSeconds());
            String dmgText = String.format(Locale.ROOT, "%.2fx", s.killerDamageMultiplier());
            String loText = s.lightsOutSeconds() <= 0 ? "Disabled" : s.lightsOutSeconds() + "s (1 team use)";

            String scatterText = s.scatterChargeEnabled()
                    ? "\nScatter Charge (slot 6): CD " + GameManager.formatDuration(s.scatterCooldownSeconds()) + " (team 30s)"
                    : "";
            String page1 = "Your Role: " + role.getDisplayName() + "\n\n" + switch (role) {
                case KILLER -> "Team: Impostor\n\nEliminate innocents. You do NOT know who the other impostors are.\n\nDamage: " + dmgText
                        + "\nKill CD: " + cdText + scatterText;
                case MAFIA_BOSS -> "Team: Impostor (Boss)\n\nBoss Compass (slot 7): shows distance while held & points to a living impostor (no names). Right-click to cycle targets. Spins if alone.\n\nDamage: " + dmgText
                        + "\nKill CD: " + cdText + scatterText;
                case SABOTEUR -> "Team: Impostor (Saboteur)\n\nLights Out (slot 9): " + loText
                        + ". Blinds all living non-impostors once per game!\n\nDamage: " + dmgText
                        + "\nKill CD: " + cdText + scatterText;
                case SNEAKY_MURDERER -> "Team: Impostor (Sneaky)\n\nShadow Cloak (slot 7): fully invisible to living players for "
                        + s.sneakyDurationSeconds() + "s (CD " + s.sneakyCooldownSeconds() + "s). Ends on combat!\n\nDamage: " + dmgText
                        + "\nKill CD: " + cdText + scatterText;
                case DETECTIVE -> "Team: Innocent\n\nRight-click a living player with your Detective Notebook (slot 9) to see their exact role privately."
                        + (s.investigationEnabled()
                            ? "\nStarts with 1 reveal, +1 every 6m (max " + s.detectiveReveals() + "). Stay within 10 blocks with LOS for 10s."
                            : "\nReveals: " + s.detectiveReveals());
                case DOCTOR -> "Team: Innocent\n\nRight-click your Protector stick (slot 9) or run /shield to secretly protect players.\n\nShields: "
                        + s.doctorShields() + "\n- Cannot shield yourself.\n- Protected players aren't told unless saved.\n- Shields vanish if you die.";
                case SCIENTIST -> "Team: Innocent\n\nRight-click your Vital Signs clock (slot 9) or run /vitals to see who is alive or dead.\n\nNo roles, locations, or causes are shown.";
                case TRACKER -> "Team: Innocent\n\nRight-click your Tracker item (slot 9) to pick a living player and see their live coords, dimension & distance for "
                        + s.trackerDurationSeconds() + "s (CD " + s.trackerCooldownSeconds() + "s).\nTarget is warned!";
                case VIGILANTE -> "Team: Innocent\n\nEliminate impostors using normal survival combat.\n\nFree innocent kills: "
                        + s.vigilanteFreeKills()
                        + "\nKilling (or popping a shield on) an innocent won't trigger the countdown until free kills run out.";
                case INNOCENT -> "Team: Innocent\n\nNo special ability. Gather, survive, watch who acts suspicious, and vote out impostors at meetings.\n\nKilling another innocent starts a "
                        + GameManager.formatDuration(s.innocentCountdownSeconds()) + " countdown.";
            };

            String roleCounts = "Game Settings (" + totalPlayers + "p)\n\n"
                    + "Impostors: " + s.killerCount()
                    + " (Boss: " + s.bossCount() + ", Sab: " + s.saboteurCount() + ", Sneaky: " + s.sneakyCount() + ")\n"
                    + "Detectives: " + s.detectiveCount() + " (" + s.detectiveReveals() + " max rev)\n"
                    + "Doctors: " + s.doctorCount() + " (" + s.doctorShields() + " shields)\n"
                    + "Scientists: " + s.scientistCount()
                    + "\nTrackers: " + s.trackerCount() + " (" + s.trackerDurationSeconds() + "s/" + s.trackerCooldownSeconds() + "s)"
                    + (s.vigilanteCount() > 0 ? "\nVigilantes: " + s.vigilanteCount() + " (" + s.vigilanteFreeKills() + " free)" : "")
                    + "\n\nKiller dmg: " + dmgText
                    + "\nLights Out: " + loText;

            String timers = "Timers & Border\n\n"
                    + "Grace: " + GameManager.formatDuration(s.graceSeconds()) + " (" + (s.graceBlockAllDamage() ? "all dmg off" : "PvP off") + ")\n"
                    + "Killer CD: " + cdText + "\n"
                    + "Innocent CD: " + GameManager.formatDuration(s.innocentCountdownSeconds()) + "\n"
                    + "Meetings: every " + GameManager.formatDuration(s.meetingIntervalSeconds()) + "\n"
                    + "Discussion: " + GameManager.formatDuration(s.discussionSeconds()) + "\n"
                    + "Vote: " + GameManager.formatDuration(s.voteSeconds()) + "\n"
                    + "Border: " + (int) s.borderStart() + " -> " + (int) s.borderEnd() + " (" + GameManager.formatDuration(s.borderShrinkSeconds()) + ")\n"
                    + "Final Hunt: " + GameManager.formatDuration(s.finalHuntSeconds()) + "\n"
                    + "Showdown: " + GameManager.formatDuration(s.showdownSeconds());

            String rules = "Rules & Flags\n\n"
                    + "Vote mode: " + (s.publicVoteMode() ? "Public" : "Anonymous") + "\n"
                    + "Vote voice: " + (s.voteVoice() ? "ON" : "Muted") + "\n"
                    + "Discussion chat: " + (s.discussionChat() ? "ON" : "OFF") + "\n"
                    + "Role items in meetings: BLOCKED\n"
                    + "Meeting freeze: " + (s.meetingFreezeEnabled() ? "ON" : "OFF") + "\n"
                    + "Death announce: " + (s.announceDeaths() ? "ON" : "OFF") + "\n"
                    + "Combat log kill: " + (s.combatLogKills() ? "ON (" + s.combatTagSeconds() + "s)" : "OFF") + "\n"
                    + "Meeting DC kill: " + (s.meetingDisconnectKills() ? "ON" : "OFF") + "\n"
                    + "Nether/End: " + (s.netherEnabled() ? "ON" : "OFF") + "/" + (s.endEnabled() ? "ON" : "OFF") + "\n"
                    + "Showdown timeout: Innocents WIN!";

            meta.setPages(List.of(page1, roleCounts, timers, rules));
            meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_ROLE_HANDBOOK);
            book.setItemMeta(meta);
        }
        return book;
    }

    private NamedTextColor roleColor(Role role) {
        return switch (role) {
            case KILLER -> NamedTextColor.RED;
            case MAFIA_BOSS -> NamedTextColor.DARK_RED;
            case SABOTEUR -> NamedTextColor.GOLD;
            case SNEAKY_MURDERER -> NamedTextColor.DARK_PURPLE;
            case DETECTIVE -> NamedTextColor.AQUA;
            case DOCTOR -> NamedTextColor.GREEN;
            case SCIENTIST -> NamedTextColor.DARK_AQUA;
            case TRACKER -> NamedTextColor.LIGHT_PURPLE;
            case VIGILANTE -> NamedTextColor.GOLD;
            case INNOCENT -> NamedTextColor.WHITE;
        };
    }

    public void giveInSlot6(Player player, ItemStack item) {
        giveInSlot(player, HOTBAR_SLOT_6, item);
    }

    public void giveInSlot7(Player player, ItemStack item) {
        giveInSlot(player, HOTBAR_SLOT_7, item);
    }

    public void giveInSlot8(Player player, ItemStack item) {
        giveInSlot(player, HOTBAR_SLOT_8, item);
    }

    public void giveInSlot9(Player player, ItemStack item) {
        giveInSlot(player, HOTBAR_SLOT_9, item);
    }

    private void giveInSlot(Player player, int preferredSlot, ItemStack item) {
        ItemStack existing = player.getInventory().getItem(preferredSlot);
        if (existing == null || existing.getType().isAir()) {
            player.getInventory().setItem(preferredSlot, item);
        } else {
            placeSafeIntoInventory(player, item, preferredSlot);
        }
    }

    public void stripSpecialItems(Player player) {
        if (player == null) return;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (isSpecialItem(item)) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    public void stripSpecialType(Player player, String targetType) {
        if (player == null || targetType == null) return;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (targetType.equals(getSpecialType(item))) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    public ItemStack findSpecialItem(Player player, String targetType) {
        if (player == null || targetType == null) return null;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (targetType.equals(getSpecialType(item))) {
                return item;
            }
        }
        return null;
    }

    private int preferredSlotForType(String type) {
        if (type == null) return HOTBAR_SLOT_9;
        return switch (type) {
            case TYPE_SCATTER_CHARGE -> HOTBAR_SLOT_6;
            case TYPE_BOSS_COMPASS, TYPE_SNEAKY_INVIS -> HOTBAR_SLOT_7;
            case TYPE_ROLE_HANDBOOK -> HOTBAR_SLOT_8;
            default -> HOTBAR_SLOT_9;
        };
    }

    private void placeSafeIntoInventory(Player player, ItemStack special) {
        placeSafeIntoInventory(player, special, preferredSlotForType(getSpecialType(special)));
    }

    private void placeSafeIntoInventory(Player player, ItemStack special, int preferredSlot) {
        Inventory inv = player.getInventory();
        ItemStack pref = inv.getItem(preferredSlot);
        if (pref == null || pref.getType().isAir()) {
            inv.setItem(preferredSlot, special);
            return;
        }
        for (int i = 0; i <= 35; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur == null || cur.getType().isAir()) {
                inv.setItem(i, special);
                return;
            }
        }
        for (int i = 9; i <= 35; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur != null && !isSpecialItem(cur)) {
                inv.setItem(i, special);
                player.getWorld().dropItemNaturally(player.getLocation(), cur);
                return;
            }
        }
        inv.setItem(preferredSlot, special);
    }

    // --- Event protections ---

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack dropped = event.getItemDrop().getItemStack();
        if (!isSpecialItem(dropped)) return;

        Player player = event.getPlayer();
        event.getItemDrop().remove();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            placeSafeIntoInventory(player, dropped.clone());
            player.sendMessage(Component.text("Role items cannot be dropped.", NamedTextColor.RED));
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEditBook(PlayerEditBookEvent event) {
        if (!event.isSigning()) return;
        Player player = event.getPlayer();
        if (isSpecialItem(player.getInventory().getItemInMainHand())
                || isSpecialItem(player.getInventory().getItemInOffHand())
                || event.getPreviousBookMeta().getPersistentDataContainer().has(specialKey, PersistentDataType.STRING)) {
            event.setSigning(false);
            player.sendMessage(Component.text("The Detective Notebook cannot be signed.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof ItemFrame)) return;
        ItemStack hand = event.getHand() == EquipmentSlot.OFF_HAND
                ? event.getPlayer().getInventory().getItemInOffHand()
                : event.getPlayer().getInventory().getItemInMainHand();
        if (isSpecialItem(hand)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("Role items cannot be placed in item frames.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (isSpecialItem(event.getPlayerItem())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("Role items cannot be placed on armor stands.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        boolean isExternalContainer = top.getType() != InventoryType.CRAFTING
                && top.getType() != InventoryType.PLAYER;
        if (!isExternalContainer) return;

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        if (event.isShiftClick() && event.getClickedInventory() != top && isSpecialItem(current)) {
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == top && isSpecialItem(cursor)) {
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == top && event.getHotbarButton() >= 0) {
            ItemStack hotbar = event.getWhoClicked().getInventory().getItem(event.getHotbarButton());
            if (isSpecialItem(hotbar)) {
                event.setCancelled(true);
            }
        }
        if (event.getClickedInventory() == top && event.getClick().name().equals("SWAP_OFFHAND")) {
            ItemStack offhand = event.getWhoClicked().getInventory().getItemInOffHand();
            if (isSpecialItem(offhand)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        boolean isExternalContainer = top.getType() != InventoryType.CRAFTING
                && top.getType() != InventoryType.PLAYER;
        if (!isExternalContainer) return;

        if (!isSpecialItem(event.getOldCursor())) return;
        int topSize = top.getSize();
        for (int slot : event.getRawSlots()) {
            if (slot < topSize) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isSpecialItem);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClick(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        String type = getSpecialType(item);
        if (type == null) return;

        // Plain role handbook always stays readable, including during meetings
        if (TYPE_ROLE_HANDBOOK.equals(type)) return;

        Player player = event.getPlayer();
        long now = System.currentTimeMillis();

        // Single-fire guard for Boss Compass so main+off hand events don't double-fire one right-click
        if (TYPE_BOSS_COMPASS.equals(type)) {
            if (event.getHand() == EquipmentSlot.OFF_HAND) {
                ItemStack main = player.getInventory().getItemInMainHand();
                if (TYPE_BOSS_COMPASS.equals(getSpecialType(main))) {
                    event.setCancelled(true);
                    return;
                }
            }
            Long last = lastCompassClickMs.get(player.getUniqueId());
            if (last != null && now - last < 150L) {
                event.setCancelled(true);
                return;
            }
            lastCompassClickMs.put(player.getUniqueId(), now);
        }

        // All non-handbook role items are blocked during meetings with clear explanation
        if (meetingBlockedCheck.getAsBoolean()) {
            event.setCancelled(true);
            String msg = TYPE_BOSS_COMPASS.equals(type)
                    ? "Compass offline until the meeting ends."
                    : "Abilities are disabled during meetings. Try again afterward.";
            sendMeetingMsgDebounced(player, now, msg);
            return;
        }

        switch (type) {
            case TYPE_DOCTOR_SHIELD -> {
                event.setCancelled(true);
                onDoctorShieldUse.accept(player);
            }
            case TYPE_SCIENTIST_VITALS -> {
                event.setCancelled(true);
                onScientistVitalsUse.accept(player);
            }
            case TYPE_TRACKER -> {
                event.setCancelled(true);
                onTrackerUse.accept(player);
            }
            case TYPE_BOSS_COMPASS -> {
                event.setCancelled(true);
                onBossCompassUse.accept(player);
            }
            case TYPE_SNEAKY_INVIS -> {
                event.setCancelled(true);
                onSneakyInvisUse.accept(player);
            }
            case TYPE_LIGHTS_OUT -> {
                event.setCancelled(true);
                onLightsOutUse.accept(player);
            }
            case TYPE_SCATTER_CHARGE -> {
                event.setCancelled(true);
                onScatterChargeUse.accept(player);
            }
            default -> {}
        }
    }

    private void sendMeetingMsgDebounced(Player player, long now, String message) {
        Long last = lastMeetingMsgMs.get(player.getUniqueId());
        if (last != null && now - last < 200L) return;
        lastMeetingMsgMs.put(player.getUniqueId(), now);
        player.sendMessage(Component.text(message, NamedTextColor.RED));
    }
}
