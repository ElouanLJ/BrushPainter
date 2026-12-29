package fr.celestia.brushpainter;

import org.bukkit.plugin.java.JavaPlugin;

public final class BrushPainter extends JavaPlugin {
    private BrushListener brushListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        brushListener = new BrushListener(this);
        getServer().getPluginManager().registerEvents(brushListener, this);
        getLogger().info("BrushPainter enabled.");
    }

    @Override
    public void onDisable() {
        if (brushListener != null) brushListener.restoreAllBrushes();
        getLogger().info("BrushPainter disabled.");
    }
}