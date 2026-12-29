package fr.celestia.brushpainter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.EnumMap;
import java.util.Map;

public final class BrushListener implements Listener {
    private static final Map<Material, DyeColor> DYES = new EnumMap<>(Material.class);
    private final BrushPainter plugin;

    static {
        for (DyeColor color : DyeColor.values()) {
            Material material = Material.matchMaterial(color.name().toLowerCase() + "_dye");
            if (material != null) DYES.put(material, color);
        }
    }

    public BrushListener(BrushPainter plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        ItemStack brush = player.getInventory().getItemInMainHand();
        if (brush.getType() != Material.BRUSH) return;
        Block block = event.getClickedBlock();
        if (block == null) return;

        DyeColor dye = DYES.get(player.getInventory().getItemInOffHand().getType());
        if (!plugin.getConfig().getBoolean("blocks.enabled", true) || dye == null) return;
        if (paint(block, dye, player, brush)) {
            event.setCancelled(true);
            refreshName(player);
        }
    }

    private boolean paint(Block block, DyeColor dye, Player player, ItemStack brush) {
        Material target = coloredVariant(block.getType(), dye);
        if (target == null || target == block.getType()) return false;

        BlockState state = block.getState();
        if (state instanceof org.bukkit.block.Banner banner) {
            if (!banner.getPatterns().isEmpty()) return false;
            banner.setType(target);
            if (!banner.update(true, false)) return false;
        } else {
            block.setType(target, false);
        }

        if (plugin.getConfig().getBoolean("blocks.consume-dye", true)) {
            ItemStack offhand = player.getInventory().getItemInOffHand();
            if (offhand.getAmount() <= 1) player.getInventory().setItemInOffHand(null);
            else offhand.setAmount(offhand.getAmount() - 1);
        }
        if (plugin.getConfig().getBoolean("blocks.damage-brush", true)) damageBrush(brush);
        spawnDust(block.getLocation().add(0.5, 0.5, 0.5), dye, "blocks");
        return true;
    }

    private Material coloredVariant(Material source, DyeColor dye) {
        String name = source.name();
        String color = dye.name();
        String[] families = {"WOOL", "CONCRETE", "CONCRETE_POWDER", "TERRACOTTA", "GLAZED_TERRACOTTA",
                "STAINED_GLASS", "STAINED_GLASS_PANE", "CARPET", "SHULKER_BOX", "CANDLE", "BED", "BANNER", "WALL_BANNER"};
        for (String family : families) {
            if (name.endsWith("_" + family)) {
                Material result = Material.matchMaterial(color + "_" + family);
                if (result != null) return result;
            }
        }
        if (source == Material.TERRACOTTA) return Material.matchMaterial(color + "_TERRACOTTA");
        return null;
    }

    private void damageBrush(ItemStack brush) {
        ItemMeta meta = brush.getItemMeta();
        if (!(meta instanceof Damageable damageable)) return;
        int next = damageable.getDamage() + 1;
        if (next >= brush.getType().getMaxDurability()) {
            brush.setAmount(0);
            return;
        }
        damageable.setDamage(next);
        brush.setItemMeta(meta);
    }

    private void updateName(Player player, DyeColor dye) {
        if (!plugin.getConfig().getBoolean("brush.dynamic-name", true)) return;
        ItemStack brush = player.getInventory().getItemInMainHand();
        if (brush.getType() != Material.BRUSH) return;
        ItemMeta meta = brush.getItemMeta();
        meta.displayName(Component.text("Pinceau " + title(dye), namedColor(dye), TextDecoration.BOLD));
        brush.setItemMeta(meta);
    }

    private NamedTextColor namedColor(DyeColor dye) {
        return switch (dye) {
            case WHITE -> NamedTextColor.WHITE; case ORANGE -> NamedTextColor.GOLD;
            case MAGENTA, PINK -> NamedTextColor.LIGHT_PURPLE; case LIGHT_BLUE -> NamedTextColor.AQUA;
            case YELLOW -> NamedTextColor.YELLOW; case LIME -> NamedTextColor.GREEN;
            case GRAY -> NamedTextColor.DARK_GRAY; case LIGHT_GRAY -> NamedTextColor.GRAY;
            case CYAN -> NamedTextColor.DARK_AQUA; case PURPLE -> NamedTextColor.DARK_PURPLE;
            case BLUE -> NamedTextColor.BLUE; case BROWN -> NamedTextColor.GOLD;
            case GREEN -> NamedTextColor.DARK_GREEN; case RED -> NamedTextColor.RED;
            case BLACK -> NamedTextColor.BLACK;
        };
    }

    private String title(DyeColor dye) {
        String value = dye.name().toLowerCase().replace('_', ' ');
        StringBuilder result = new StringBuilder();
        for (String word : value.split(" ")) {
            if (!result.isEmpty()) result.append(' ');
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return result.toString();
    }

    private void spawnDust(Location location, DyeColor dye, String section) {
        if (!plugin.getConfig().getBoolean(section + ".particles.enabled", true)) return;
        Color color = dye.getColor();
        int count = plugin.getConfig().getInt(section + ".particles.count", 24);
        double spread = plugin.getConfig().getDouble(section + ".particles.spread", 0.45);
        float size = (float) plugin.getConfig().getDouble(section + ".particles.size", 1.2);
        location.getWorld().spawnParticle(Particle.DUST, location, count, spread, spread, spread, 0,
                new Particle.DustOptions(color, size));
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) { refreshName(event.getPlayer()); }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) { refreshName(event.getPlayer()); }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { restore(event.getPlayer()); }

    private void refreshName(Player player) {
        ItemStack brush = player.getInventory().getItemInMainHand();
        if (brush.getType() != Material.BRUSH) return;
        DyeColor dye = DYES.get(player.getInventory().getItemInOffHand().getType());
        if (dye == null) restore(player);
        else updateName(player, dye);
    }

    private void restore(Player player) {
        ItemStack brush = player.getInventory().getItemInMainHand();
        if (brush.getType() == Material.BRUSH && brush.hasItemMeta()) {
            ItemMeta meta = brush.getItemMeta();
            meta.displayName(null);
            brush.setItemMeta(meta);
        }
    }

    public void restoreAllBrushes() {
        for (Player player : plugin.getServer().getOnlinePlayers()) restore(player);
    }
}