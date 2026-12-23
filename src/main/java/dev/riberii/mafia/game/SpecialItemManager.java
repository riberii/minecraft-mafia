package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.Role;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.ArmorStand;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Consumer;

/**
 * Creates and protects role special items:
 * - Detective Notebook (WRITABLE_BOOK)
 * - Doctor Shield (SHIELD)
 * - Scientist Vital Signs (CLOCK)
 *
 * Rules:
 * - Always placed in slot index 8 (9th hotbar slot).
 * - Cannot be dropped (returns to an empty slot; if full, swaps into a non-hotbar slot and drops that item).
 * - Cannot be stored in containers, item frames, or armor stands.
 * - Detective notebook cannot be signed.
 * - Vanish on death and never drop.
 */
public final class SpecialItemManager implements Listener {

    public static final int HOTBAR_SLOT_8 = 7;
    public static final int HOTBAR_SLOT_9 = 8;

    public static final String TYPE_DETECTIVE_BOOK = "detective_book";
    public static final String TYPE_DOCTOR_SHIELD = "doctor_shield";
    public static final String TYPE_SCIENTIST_VITALS = "scientist_vitals";
    public static final String TYPE_ROLE_HANDBOOK = "role_handbook";

    private final JavaPlugin plugin;
    private final NamespacedKey specialKey;
    private final NamespacedKey bookKey;
    private Consumer<Player> onDoctorShieldUse = p -> {};
    private Consumer<Player> onScientistVitalsUse = p -> {};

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

    public ItemStack createDoctorShieldItem() {
        ItemStack item = new ItemStack(Material.SHIELD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Doctor Shield", NamedTextColor.GREEN, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("Right-click to open the shield menu (/shield).", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)
        ));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_DOCTOR_SHIELD);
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

            String page1 = "Your Role: " + role.getDisplayName() + "\n\n" + switch (role) {
                case KILLER -> "Team: Killer\n\nEliminate innocents using normal survival combat. You do NOT know who the other killers are.\n\nKill Cooldown: "
                        + GameManager.formatDuration(s.killerCooldownSeconds())
                        + "\nDuring cooldown, all damage you deal to any player is blocked. You get no message after kills; watch your action bar for remaining cooldown.";
                case DETECTIVE -> "Team: Innocent\n\nRight-click a living player with your Detective Notebook (slot 9) to see their exact role privately above their head while they stay alive.\n\nReveals: "
                        + s.detectiveReveals() + "\nYou can write notes in the notebook, but it cannot be signed or dropped.";
                case DOCTOR -> "Team: Innocent\n\nRight-click your Shield (slot 9) or run /shield to secretly protect players.\n\nShields: "
                        + s.doctorShields() + " (independent)\n- Cannot shield yourself.\n- Protected players aren't told unless saved.\n- Shield pop teleports them inside the border & consumes 1 shield.\n- Shields vanish if you die.";
                case SCIENTIST -> "Team: Innocent\n\nRight-click your Vital Signs clock (slot 9) or run /vitals to see who is alive or dead.\n\nNo roles, locations, or causes are shown.\nKeep your clock safe in slot 9!";
                case VIGILANTE -> "Team: Innocent\n\nEliminate killers using normal survival combat.\n\nFree innocent kills: "
                        + s.vigilanteFreeKills()
                        + "\nKilling (or popping a shield on) an innocent won't trigger the countdown until your free kills run out. Killing a killer never uses a charge.";
                case INNOCENT -> "Team: Innocent\n\nYou have no special ability. Gather, survive, watch who acts suspicious, and vote out the killers at meetings.\n\nKilling another innocent starts a "
                        + GameManager.formatDuration(s.innocentCountdownSeconds()) + " countdown before death.";
            };

            String roleCounts = "Game Settings (" + totalPlayers + "p)\n\n"
                    + "Killers: " + s.killerCount() + "\n"
                    + "Detectives: " + s.detectiveCount() + " (" + s.detectiveReveals() + " reveals)\n"
                    + "Doctors: " + s.doctorCount() + " (" + s.doctorShields() + " shields)\n"
                    + "Scientists: " + s.scientistCount()
                    + (s.vigilanteCount() > 0 ? "\nVigilantes: " + s.vigilanteCount() + " (" + s.vigilanteFreeKills() + " free)" : "")
                    + "\n\nWin:\n- Town: all killers dead\n- Killers: >= innocents";

            String timers = "Timers & Border\n\n"
                    + "Grace: " + GameManager.formatDuration(s.graceSeconds()) + " (" + (s.graceBlockAllDamage() ? "all dmg off" : "PvP off") + ")\n"
                    + "Killer CD: " + GameManager.formatDuration(s.killerCooldownSeconds()) + "\n"
                    + "Innocent CD: " + GameManager.formatDuration(s.innocentCountdownSeconds()) + "\n"
                    + "Meetings: every " + GameManager.formatDuration(s.meetingIntervalSeconds()) + "\n"
                    + "Discussion: " + GameManager.formatDuration(s.discussionSeconds()) + "\n"
                    + "Vote: " + GameManager.formatDuration(s.voteSeconds()) + "\n"
                    + "Border: " + (int) s.borderStart() + " -> " + (int) s.borderEnd() + " (" + GameManager.formatDuration(s.borderShrinkSeconds()) + ")";

            String rules = "Rules & Flags\n\n"
                    + "Vote mode: " + (s.publicVoteMode() ? "Public" : "Anonymous") + "\n"
                    + "Vote voice: " + (s.voteVoice() ? "ON" : "Muted") + "\n"
                    + "Discussion chat: " + (s.discussionChat() ? "ON" : "OFF") + "\n"
                    + "Death announce: " + (s.announceDeaths() ? "ON" : "OFF") + "\n"
                    + "Combat log kill: " + (s.combatLogKills() ? "ON (" + s.combatTagSeconds() + "s)" : "OFF") + "\n"
                    + "Meeting DC kill: " + (s.meetingDisconnectKills() ? "ON" : "OFF") + "\n"
                    + "Meeting shield: " + (s.meetingShieldPopTeleport() ? "Teleport" : "Stay") + "\n"
                    + "Nether/End: " + (s.netherEnabled() ? "ON" : "OFF") + "/" + (s.endEnabled() ? "ON" : "OFF");

            meta.setPages(List.of(page1, roleCounts, timers, rules));
            meta.getPersistentDataContainer().set(specialKey, PersistentDataType.STRING, TYPE_ROLE_HANDBOOK);
            book.setItemMeta(meta);
        }
        return book;
    }

    private NamedTextColor roleColor(Role role) {
        return switch (role) {
            case KILLER -> NamedTextColor.RED;
            case DETECTIVE -> NamedTextColor.AQUA;
            case DOCTOR -> NamedTextColor.GREEN;
            case SCIENTIST -> NamedTextColor.DARK_AQUA;
            case VIGILANTE -> NamedTextColor.GOLD;
            case INNOCENT -> NamedTextColor.WHITE;
        };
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

    private void placeSafeIntoInventory(Player player, ItemStack special) {
        String type = getSpecialType(special);
        int preferred = TYPE_ROLE_HANDBOOK.equals(type) ? HOTBAR_SLOT_8 : HOTBAR_SLOT_9;
        placeSafeIntoInventory(player, special, preferred);
    }

    private void placeSafeIntoInventory(Player player, ItemStack special, int preferredSlot) {
        Inventory inv = player.getInventory();
        ItemStack pref = inv.getItem(preferredSlot);
        if (pref == null || pref.getType().isAir()) {
            inv.setItem(preferredSlot, special);
            return;
        }
        // Any empty storage slot (0-35)
        for (int i = 0; i <= 35; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur == null || cur.getType().isAir()) {
                inv.setItem(i, special);
                return;
            }
        }
        // Inventory completely full: take a non-hotbar slot (9-35) and drop what was there
        for (int i = 9; i <= 35; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur != null && !isSpecialItem(cur)) {
                inv.setItem(i, special);
                player.getWorld().dropItemNaturally(player.getLocation(), cur);
                return;
            }
        }
        // Extreme fallback
        inv.setItem(preferredSlot, special);
    }

    // --- Event protections ---

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack dropped = event.getItemDrop().getItemStack();
        if (!isSpecialItem(dropped)) return;

        Player player = event.getPlayer();
        event.getItemDrop().remove();
        // Wait 1 tick so inventory reflects post-drop state, then re-insert safely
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

        // Block moving a special item into an external container via click/shift-click
        if (event.isShiftClick() && event.getClickedInventory() != top && isSpecialItem(current)) {
            event.setCancelled(true);
            return;
        }
        if (event.getClickedInventory() == top && isSpecialItem(cursor)) {
            event.setCancelled(true);
            return;
        }
        // Block number-key hotbar swap into external container
        if (event.getClickedInventory() == top && event.getHotbarButton() >= 0) {
            ItemStack hotbar = event.getWhoClicked().getInventory().getItem(event.getHotbarButton());
            if (isSpecialItem(hotbar)) {
                event.setCancelled(true);
            }
        }
        // Block clicking swap-hand (F) into external container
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

        if (TYPE_DOCTOR_SHIELD.equals(type)) {
            event.setCancelled(true);
            onDoctorShieldUse.accept(event.getPlayer());
        } else if (TYPE_SCIENTIST_VITALS.equals(type)) {
            event.setCancelled(true);
            onScientistVitalsUse.accept(event.getPlayer());
        }
    }
}
