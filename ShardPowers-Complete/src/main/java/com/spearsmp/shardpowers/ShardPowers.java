package com.spearsmp.shardpowers;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

public final class ShardPowers extends JavaPlugin implements Listener, CommandExecutor {
    private NamespacedKey shardKey;
    private final Map<UUID, Long> laserCooldowns = new HashMap<>();
    private final Map<UUID, Long> dodgeCooldowns = new HashMap<>();
    private final Random random = new Random();

    private enum Shard {
        BLUE("Blue Speed Shard", Material.BLUE_STAINED_GLASS, Color.BLUE, "Slowness"),
        RED("Red Strength Shard", Material.RED_STAINED_GLASS, Color.RED, "Weakness"),
        YELLOW("Yellow Resistance Shard", Material.YELLOW_STAINED_GLASS, Color.YELLOW, "Vulnerability"),
        GREEN("Green Nature Shard", Material.LIME_STAINED_GLASS, Color.LIME, "Root"),
        ORANGE("Orange Fire Shard", Material.ORANGE_STAINED_GLASS, Color.ORANGE, "Cooling"),
        PURPLE("Purple Absorption Shard", Material.PURPLE_STAINED_GLASS, Color.PURPLE, "Absorption drain"),
        PINK("Pink Regeneration Shard", Material.PINK_STAINED_GLASS, Color.FUCHSIA, "Healing block"),
        BROWN("Brown Conduit Shard", Material.BROWN_STAINED_GLASS, Color.fromRGB(139, 69, 19), "Conduit disruption"),
        BLACK("Black Corrupted Shard", Material.BLACK_STAINED_GLASS, Color.BLACK, "Corruption");

        final String display;
        final Material material;
        final Color color;
        final String laser;
        Shard(String display, Material material, Color color, String laser) {
            this.display = display; this.material = material; this.color = color; this.laser = laser;
        }
        static Shard from(String s) {
            try { return valueOf(s.toUpperCase(Locale.ROOT)); }
            catch (Exception ex) { return null; }
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        shardKey = new NamespacedKey(this, "shard_type");
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("shard")).setExecutor(this);
        getLogger().info("ShardPowers enabled. Use /shard give <player> <type>.");
    }

    private ItemStack makeShard(Shard shard) {
        ItemStack item = new ItemStack(shard.material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(shard.color + "✦ " + shard.display);
        meta.setLore(List.of(ChatColor.GRAY + "Sneak + right-click: " + shard.laser + " laser",
                ChatColor.DARK_GRAY + "ShardPowers"));
        meta.getPersistentDataContainer().set(shardKey, PersistentDataType.STRING, shard.name());
        item.setItemMeta(meta);
        return item;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 3 || !args[0].equalsIgnoreCase("give")) {
            sender.sendMessage(ChatColor.YELLOW + "Usage: /shard give <player> <shard>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        Shard shard = Shard.from(args[2]);
        if (target == null || shard == null) {
            sender.sendMessage(ChatColor.RED + "Player not found or invalid shard type.");
            return true;
        }
        target.getInventory().addItem(makeShard(shard));
        sender.sendMessage(ChatColor.GREEN + "Gave " + shard.display + " to " + target.getName() + ".");
        return true;
    }

    private Shard heldShard(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(shardKey, PersistentDataType.STRING);
        return id == null ? null : Shard.from(id);
    }

    @EventHandler(ignoreCancelled = true)
    public void onUse(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        Player player = event.getPlayer();
        if (!player.isSneaking()) return;
        Shard shard = heldShard(player);
        if (shard == null) return;
        event.setCancelled(true);
        long now = System.currentTimeMillis();
        long ready = laserCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < ready) {
            player.sendMessage(ChatColor.RED + "Laser cooldown: " + ((ready - now + 999) / 1000) + "s");
            return;
        }
        int cooldown = Math.max(1, getConfig().getInt("laser.cooldown-seconds", 8));
        laserCooldowns.put(player.getUniqueId(), now + cooldown * 1000L);
        fireLaser(player, shard);
    }

    private void fireLaser(Player player, Shard shard) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().normalize();
        double range = getConfig().getDouble("laser.range", 28.0);
        double step = Math.max(0.15, getConfig().getDouble("laser.step-size", 0.35));
        double damage = getConfig().getDouble("laser.damage", 10.0);
        Set<UUID> hit = new HashSet<>();
        World world = player.getWorld();

        for (double d = 0; d <= range; d += step) {
            Location point = eye.clone().add(direction.clone().multiply(d));
            if (!point.getBlock().isPassable()) break;
            world.spawnParticle(Particle.DUST, point, 2,
                    new Particle.DustOptions(shard.color, 1.35f));
            world.spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
            for (Entity entity : world.getNearbyEntities(point, 0.65, 0.65, 0.65)) {
                if (!(entity instanceof LivingEntity target) || target.equals(player)
                        || target instanceof ArmorStand || hit.contains(target.getUniqueId())) continue;
                hit.add(target.getUniqueId());
                damageTarget(player, target, damage);
                applyLaserEffect(player, target, shard);
                world.spawnParticle(Particle.EXPLOSION, target.getLocation().add(0, 1, 0), 1);
                world.playSound(target.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.65f, 1.5f);
                if (!getConfig().getBoolean("laser.pierce-entities", true)) return;
            }
        }
        world.playSound(player.getLocation(), Sound.ENTITY_BEACON_POWER_SELECT, 0.6f, 1.8f);
    }

    private void damageTarget(Player player, LivingEntity target, double amount) {
        // MAGIC damage is used for the configured armor-bypass behavior.
        if (getConfig().getBoolean("laser.bypass-armor", true)) {
            target.damage(amount, player);
            target.setNoDamageTicks(0);
            target.damage(0.01, player);
        } else {
            target.damage(amount, player);
        }
    }

    private void applyLaserEffect(Player shooter, LivingEntity target, Shard shard) {
        switch (shard) {
            case BLUE -> target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,
                    20 * getConfig().getInt("effects.blue-slow-seconds", 3), 2));
            case RED -> target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,
                    20 * getConfig().getInt("effects.red-weakness-seconds", 4), 1));
            case YELLOW -> target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,
                    20 * getConfig().getInt("effects.yellow-vulnerability-seconds", 3), 2));
            case GREEN -> target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,
                    20 * getConfig().getInt("laser.root-seconds", 2), 10));
            case ORANGE -> {
                target.setFireTicks(0);
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,
                        20 * getConfig().getInt("effects.orange-cooling-seconds", 4), 0));
            }
            case PURPLE -> target.removePotionEffect(PotionEffectType.ABSORPTION);
            case PINK -> target.addPotionEffect(new PotionEffect(PotionEffectType.WITHER,
                    20 * getConfig().getInt("effects.pink-healing-block-seconds", 3), 0));
            case BROWN -> {
                target.removePotionEffect(PotionEffectType.CONDUIT_POWER);
                target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS,
                        20 * getConfig().getInt("effects.brown-conduit-disruption-seconds", 4), 0));
            }
            case BLACK -> {
                int duration = 20 * getConfig().getInt("black.corrupted-duration-seconds", 4);
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, duration, 1));
                target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, duration, 0));
                target.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, duration, 0));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGreenDodge(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (heldShard(player) != Shard.GREEN) return;
        long now = System.currentTimeMillis();
        long ready = dodgeCooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (now < ready) return;
        double chance = getConfig().getDouble("green.dodge-chance-percent", 15.0);
        if (random.nextDouble() * 100.0 >= chance) return;
        event.setCancelled(true);
        int cooldown = Math.max(1, getConfig().getInt("green.dodge-cooldown-seconds", 5));
        dodgeCooldowns.put(player.getUniqueId(), now + cooldown * 1000L);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 12, .4, .5, .4);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, .7f, 1.7f);
        player.sendActionBar(ChatColor.GREEN + "Nature's Reflex!");
    }
}
