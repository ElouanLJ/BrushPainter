package fr.celestia.brushpainter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Art;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Banner;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.ShulkerBox;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class BrushListener implements Listener {
    private static final Map<Material, DyeColor> DYES = new EnumMap<>(Material.class);
    private static final List<String> COLOR_FAMILIES = List.of(
            "WOOL", "CONCRETE", "CONCRETE_POWDER", "TERRACOTTA", "GLAZED_TERRACOTTA",
            "STAINED_GLASS", "STAINED_GLASS_PANE", "CARPET", "SHULKER_BOX",
            "CANDLE", "BED", "WALL_BANNER", "BANNER"
    );

    private final BrushPainter plugin;
    private final NamespacedKey dynamicMarkerKey;
    private final NamespacedKey originalNameKey;
    private final NamespacedKey originalModelKey;

    static {
        for (DyeColor dye : DyeColor.values()) {
            Material material = Material.matchMaterial(dye.name().toLowerCase() + "_dye");
            if (material != null) DYES.put(material, dye);
        }
    }

    public BrushListener(BrushPainter plugin) {
        this.plugin = plugin;
        this.dynamicMarkerKey = new NamespacedKey(plugin, "dynamic_brush");
        this.originalNameKey = new NamespacedKey(plugin, "original_name");
        this.originalModelKey = new NamespacedKey(plugin, "original_model");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!plugin.getConfig().getBoolean("blocks.enabled", true)) return;

        Player player = event.getPlayer();
        ItemStack brush = player.getInventory().getItemInMainHand();
        if (brush.getType() != Material.BRUSH) return;

        DyeColor dye = DYES.get(player.getInventory().getItemInOffHand().getType());
        if (dye == null) {
            refreshPlayer(player);
            return;
        }

        Block block = event.getClickedBlock();
        if (block == null || !paintBlock(block, dye, player, brush)) return;

        event.setCancelled(true);
        refreshPlayer(player);
    }

    private boolean paintBlock(Block block, DyeColor dye, Player player, ItemStack brush) {
        // Capture the server-side game mode before changing the block.
        boolean creative = player.getGameMode() == GameMode.CREATIVE;
        Material target = resolveColoredMaterial(block.getType(), dye);
        if (target == null || target == block.getType()) return false;

        BlockState oldState = block.getState();
        BlockData oldData = block.getBlockData();
        BlockData targetData;
        try {
            String oldString = oldData.getAsString();
            int propertiesIndex = oldString.indexOf('[');
            String properties = propertiesIndex >= 0 ? oldString.substring(propertiesIndex) : "";
            targetData = Bukkit.createBlockData(target.getKey().asString() + properties);
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Unable to preserve block data while painting " + block.getType());
            return false;
        }

        ItemStack[] shulkerContents = null;
        String shulkerName = null;
        String shulkerLock = null;
        if (oldState instanceof ShulkerBox shulker) {
            shulkerContents = cloneContents(shulker.getInventory().getContents());
            shulkerName = shulker.getCustomName();
            shulkerLock = shulker.getLock();
        }

        if (oldState instanceof Banner banner && !banner.getPatterns().isEmpty()) {
            return false;
        }

        block.setType(target, false);
        block.setBlockData(targetData, false);

        if (oldState instanceof ShulkerBox && shulkerContents != null) {
            BlockState newState = block.getState();
            if (newState instanceof ShulkerBox shulker) {
                shulker.getInventory().setContents(shulkerContents);
                shulker.setCustomName(shulkerName);
                shulker.setLock(shulkerLock);
                shulker.update(true, false);
            }
        }

        // Creative mode never consumes dye and never damages the brush,
        // regardless of the configuration values.
        if (!creative) {
            if (plugin.getConfig().getBoolean("blocks.consume-dye", true)) {
                consumeOffhandDye(player);
            }
            if (plugin.getConfig().getBoolean("blocks.damage-brush", true)) {
                damageBrush(player, brush);
            }
        }

        spawnBlockDust(block.getLocation().add(0.5, 0.5, 0.5), dye);
        return true;
    }

    private ItemStack[] cloneContents(ItemStack[] contents) {
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        return copy;
    }

    private Material resolveColoredMaterial(Material source, DyeColor dye) {
        String sourceName = source.name();
        String family = null;

        if (source == Material.GLASS) family = "STAINED_GLASS";
        else if (source == Material.GLASS_PANE) family = "STAINED_GLASS_PANE";
        else if (source == Material.TERRACOTTA) family = "TERRACOTTA";
        else {
            for (String candidate : COLOR_FAMILIES) {
                if (sourceName.equals(candidate) || sourceName.endsWith("_" + candidate)) {
                    family = candidate;
                    break;
                }
            }
        }

        if (family == null) return null;
        Material result = Material.matchMaterial(dye.name() + "_" + family);
        return result != null && result.isBlock() ? result : null;
    }

    private void consumeOffhandDye(Player player) {
        ItemStack dye = player.getInventory().getItemInOffHand();
        if (dye.getAmount() <= 1) player.getInventory().setItemInOffHand(null);
        else dye.setAmount(dye.getAmount() - 1);
    }

    private void damageBrush(Player player, ItemStack brush) {
        if (player.getGameMode() == GameMode.CREATIVE) return;

        ItemMeta meta = brush.getItemMeta();
        if (!(meta instanceof Damageable damageable)) return;

        int maxDurability = brush.getType().getMaxDurability();
        int nextDamage = damageable.getDamage() + 1;
        if (nextDamage >= maxDurability) {
            player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
            return;
        }

        damageable.setDamage(nextDamage);
        brush.setItemMeta(meta);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPaintingInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!plugin.getConfig().getBoolean("painting.enabled", true)) return;
        if (!(event.getRightClicked() instanceof Painting painting)) return;

        Player player = event.getPlayer();
        if (player.getInventory().getItemInMainHand().getType() != Material.BRUSH) return;

        Art current = painting.getArt();
        List<Art> compatible = Arrays.stream(Art.values())
                .filter(art -> art.getBlockWidth() == current.getBlockWidth()
                        && art.getBlockHeight() == current.getBlockHeight())
                .toList();

        if (compatible.size() < 2) return;

        int currentIndex = compatible.indexOf(current);
        int direction = player.isSneaking() ? -1 : 1;
        int nextIndex = Math.floorMod(currentIndex + direction, compatible.size());
        Art next = compatible.get(nextIndex);

        if (!painting.setArt(next, false)) return;

        event.setCancelled(true);
        spawnPaintingDust(painting.getLocation());
    }

    private void spawnBlockDust(Location location, DyeColor dye) {
        if (!plugin.getConfig().getBoolean("blocks.particles.enabled", true)) return;
        int count = plugin.getConfig().getInt("blocks.particles.count", 24);
        double spread = plugin.getConfig().getDouble("blocks.particles.spread", 0.45);
        float size = (float) plugin.getConfig().getDouble("blocks.particles.size", 1.2);
        location.getWorld().spawnParticle(
                Particle.DUST, location, count, spread, spread, spread, 0,
                new Particle.DustOptions(dye.getColor(), size)
        );
    }

    private void spawnPaintingDust(Location location) {
        if (!plugin.getConfig().getBoolean("painting.particles.enabled", true)) return;
        int count = plugin.getConfig().getInt("painting.particles.count", 32);
        double spread = plugin.getConfig().getDouble("painting.particles.spread", 0.65);
        float size = (float) plugin.getConfig().getDouble("painting.particles.size", 1.25);
        int red = plugin.getConfig().getInt("painting.particles.red", 139);
        int green = plugin.getConfig().getInt("painting.particles.green", 124);
        int blue = plugin.getConfig().getInt("painting.particles.blue", 255);
        Color color = Color.fromRGB(clamp(red), clamp(green), clamp(blue));
        location.getWorld().spawnParticle(
                Particle.DUST, location.clone().add(0, 0.5, 0), count,
                spread, spread, 0.18, 0, new Particle.DustOptions(color, size)
        );
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        PlayerInventory inventory = event.getPlayer().getInventory();
        ItemStack previous = inventory.getItem(event.getPreviousSlot());
        restoreBrush(previous);
        inventory.setItem(event.getPreviousSlot(), previous);
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            restoreBrush(event.getCurrentItem());
            scheduleRefresh(player);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack dropped = event.getItemDrop().getItemStack();
        restoreBrush(dropped);
        event.getItemDrop().setItemStack(dropped);
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        restorePlayerInventory(event.getPlayer());
    }

    private void scheduleRefresh(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) refreshPlayer(player);
        });
    }

    private void refreshPlayer(Player player) {
        PlayerInventory inventory = player.getInventory();
        int heldSlot = inventory.getHeldItemSlot();

        for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
            if (slot == heldSlot) continue;
            ItemStack item = inventory.getItem(slot);
            restoreBrush(item);
            inventory.setItem(slot, item);
        }
        ItemStack offhand = inventory.getItemInOffHand();
        restoreBrush(offhand);
        inventory.setItemInOffHand(offhand);

        ItemStack held = inventory.getItemInMainHand();
        if (held.getType() != Material.BRUSH) return;

        DyeColor dye = DYES.get(inventory.getItemInOffHand().getType());
        if (dye == null) restoreBrush(held);
        else applyDynamicAppearance(held, dye);
        inventory.setItemInMainHand(held);
    }

    private void applyDynamicAppearance(ItemStack brush, DyeColor dye) {
        ItemMeta meta = brush.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();

        if (!data.has(dynamicMarkerKey, PersistentDataType.BYTE)) {
            Component oldName = meta.displayName();
            data.set(originalNameKey, PersistentDataType.STRING,
                    oldName == null ? "__NONE__" : GsonComponentSerializer.gson().serialize(oldName));

            NamespacedKey oldModel = meta.getItemModel();
            data.set(originalModelKey, PersistentDataType.STRING,
                    oldModel == null ? "__NONE__" : oldModel.toString());
            data.set(dynamicMarkerKey, PersistentDataType.BYTE, (byte) 1);
        }

        if (plugin.getConfig().getBoolean("brush.dynamic-name", true)) {
            meta.displayName(Component.text("Pinceau " + title(dye), namedColor(dye), TextDecoration.BOLD));
        }
        if (plugin.getConfig().getBoolean("brush.dynamic-model", true)) {
            String modelPath = "brush/" + dye.name().toLowerCase();
            meta.setItemModel(new NamespacedKey(plugin, modelPath));
        }
        brush.setItemMeta(meta);
    }

    private void restoreBrush(ItemStack item) {
        if (item == null || item.getType() != Material.BRUSH || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();
        if (!data.has(dynamicMarkerKey, PersistentDataType.BYTE)) return;

        String oldName = data.get(originalNameKey, PersistentDataType.STRING);
        if (oldName == null || oldName.equals("__NONE__")) {
            meta.displayName(null);
        } else {
            try {
                meta.displayName(GsonComponentSerializer.gson().deserialize(oldName));
            } catch (RuntimeException exception) {
                meta.displayName(null);
            }
        }

        String oldModel = data.get(originalModelKey, PersistentDataType.STRING);
        if (oldModel == null || oldModel.equals("__NONE__")) {
            meta.setItemModel(null);
        } else {
            meta.setItemModel(NamespacedKey.fromString(oldModel));
        }

        data.remove(dynamicMarkerKey);
        data.remove(originalNameKey);
        data.remove(originalModelKey);
        item.setItemMeta(meta);
    }

    private void restorePlayerInventory(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
            ItemStack item = inventory.getItem(slot);
            restoreBrush(item);
            inventory.setItem(slot, item);
        }
        ItemStack[] armor = inventory.getArmorContents();
        for (ItemStack item : armor) restoreBrush(item);
        inventory.setArmorContents(armor);
        ItemStack offhand = inventory.getItemInOffHand();
        restoreBrush(offhand);
        inventory.setItemInOffHand(offhand);
    }

    public void restoreAllBrushes() {
        for (Player player : plugin.getServer().getOnlinePlayers()) restorePlayerInventory(player);
    }

    private NamedTextColor namedColor(DyeColor dye) {
        return switch (dye) {
            case WHITE -> NamedTextColor.WHITE;
            case ORANGE -> NamedTextColor.GOLD;
            case MAGENTA, PINK -> NamedTextColor.LIGHT_PURPLE;
            case LIGHT_BLUE -> NamedTextColor.AQUA;
            case YELLOW -> NamedTextColor.YELLOW;
            case LIME -> NamedTextColor.GREEN;
            case GRAY -> NamedTextColor.DARK_GRAY;
            case LIGHT_GRAY -> NamedTextColor.GRAY;
            case CYAN -> NamedTextColor.DARK_AQUA;
            case PURPLE -> NamedTextColor.DARK_PURPLE;
            case BLUE -> NamedTextColor.BLUE;
            case BROWN -> NamedTextColor.GOLD;
            case GREEN -> NamedTextColor.DARK_GREEN;
            case RED -> NamedTextColor.RED;
            case BLACK -> NamedTextColor.BLACK;
        };
    }

    private String title(DyeColor dye) {
        return switch (dye) {
            case WHITE -> "Blanc";
            case ORANGE -> "Orange";
            case MAGENTA -> "Magenta";
            case LIGHT_BLUE -> "Bleu clair";
            case YELLOW -> "Jaune";
            case LIME -> "Vert clair";
            case PINK -> "Rose";
            case GRAY -> "Gris";
            case LIGHT_GRAY -> "Gris clair";
            case CYAN -> "Cyan";
            case PURPLE -> "Violet";
            case BLUE -> "Bleu";
            case BROWN -> "Marron";
            case GREEN -> "Vert";
            case RED -> "Rouge";
            case BLACK -> "Noir";
        };
    }
}