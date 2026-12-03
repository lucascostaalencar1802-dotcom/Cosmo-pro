package br.cosmo.pro;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import org.bukkit.NamespacedKey;

import java.util.*;

public class CosmoPro extends JavaPlugin implements Listener {

    private NamespacedKey gemKey;

    private final Map<String, UUID> owners = new HashMap<>();
    private final Map<UUID, String> pending = new HashMap<>();

    private final Map<String, String> names = Map.of(
        "forca", "Joia da Força",
        "teleporte", "Joia do Teleporte",
        "vida", "Joia da Vida",
        "crescimento", "Joia do Crescimento",
        "fogo", "Joia do Fogo",
        "resistencia", "Joia da Resistência"
    );

    @Override
    public void onEnable() {
        gemKey = new NamespacedKey(this, "cosmo_gem");

        for (String gem : names.keySet()) {
            String saved = getConfig().getString("owners." + gem);
            if (saved != null) {
                owners.put(gem, UUID.fromString(saved));
            }
        }

        Bukkit.getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                applyPowers(player);
            }
        }, 20L, 20L);

        getLogger().info("COSMO PRO ativado!");
    }

    @Override
    public void onDisable() {
        saveOwners();
    }

    private void saveOwners() {
        for (String gem : names.keySet()) {
            UUID owner = owners.get(gem);
            getConfig().set(
                "owners." + gem,
                owner == null ? null : owner.toString()
            );
        }
        saveConfig();
    }

    private ItemStack createGem(String gem) {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();

        meta.setDisplayName(
            ChatColor.LIGHT_PURPLE + names.get(gem)
        );

        meta.setLore(Arrays.asList(
            ChatColor.GOLD + "COSMO PRO",
            ChatColor.GRAY + "Joia única do servidor",
            ChatColor.DARK_PURPLE + "Poder especial"
        ));

        meta.getPersistentDataContainer().set(
            gemKey,
            PersistentDataType.STRING,
            gem
        );

        item.setItemMeta(meta);
        return item;
    }

    private String getGem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;

        return item.getItemMeta()
            .getPersistentDataContainer()
            .get(gemKey, PersistentDataType.STRING);
    }

    private boolean hasGem(Player player, String gem) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (gem.equals(getGem(item))) return true;
        }
        return false;
    }

    private void removeGem(Player player, String gem) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);

            if (gem.equals(getGem(item))) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    private void giveGem(Player player, String gem) {
        if (!hasGem(player, gem)) {
            player.getInventory().addItem(createGem(gem));
        }
    }

    private void applyPowers(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            String gem = getGem(item);

            if (gem == null) continue;

            switch (gem) {
                case "forca" ->
                    effect(player, PotionEffectType.STRENGTH, 1);

                case "vida" -> {
                    effect(player, PotionEffectType.HEALTH_BOOST, 1);
                    effect(player, PotionEffectType.REGENERATION, 0);
                }

                case "crescimento" ->
                    effect(player, PotionEffectType.JUMP_BOOST, 1);

                case "fogo" ->
                    effect(player, PotionEffectType.FIRE_RESISTANCE, 0);

                case "resistencia" ->
                    effect(player, PotionEffectType.RESISTANCE, 0);

                case "teleporte" -> {
                    // Ativada ao clicar com a joia.
                }
            }
        }
    }

    private void effect(
        Player player,
        PotionEffectType type,
        int amplifier
    ) {
        player.addPotionEffect(new PotionEffect(
            type, 60, amplifier, true, false, true
        ));
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR &&
            event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        String gem = getGem(event.getItem());

        if (!"teleporte".equals(gem)) return;

        Player player = event.getPlayer();

        Location destination = player.getLocation();
        destination.add(
            destination.getDirection().normalize().multiply(5)
        );

        if (destination.getBlock().isPassable() &&
            destination.clone().add(0, 1, 0).getBlock().isPassable()) {

            player.teleport(destination);
            player.sendMessage(
                ChatColor.LIGHT_PURPLE +
                "Joia do Teleporte ativada!"
            );
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();

        for (String gem : names.keySet()) {
            if (!hasGem(victim, gem)) continue;

            event.getDrops().removeIf(
                item -> gem.equals(getGem(item))
            );

            if (killer != null && !killer.equals(victim)) {
                owners.put(gem, killer.getUniqueId());
                pending.put(killer.getUniqueId(), gem);

                killer.sendMessage(
                    ChatColor.GOLD +
                    "Você conquistou " + names.get(gem) + "!"
                );

            } else {
                pending.put(victim.getUniqueId(), gem);
            }

            removeGem(victim, gem);
        }

        saveOwners();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();

        Bukkit.getScheduler().runTask(this, () -> {
            String gem = pending.remove(player.getUniqueId());

            if (gem != null) {
                giveGem(player, gem);
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        Bukkit.getScheduler().runTask(this, () -> {
            for (String gem : names.keySet()) {
                if (player.getUniqueId().equals(owners.get(gem))) {
                    giveGem(player, gem);
                }
            }
        });
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (getGem(event.getItemDrop().getItemStack()) != null) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(
                ChatColor.RED + "Você não pode jogar uma joia fora!"
            );
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (getGem(event.getCurrentItem()) != null &&
            event.getClickedInventory() != null &&
            event.getClickedInventory() != event.getWhoClicked().getInventory()) {
            event.setCancelled(true);
        }
    }

    @Override
    public boolean onCommand(
        org.bukkit.command.CommandSender sender,
        org.bukkit.command.Command command,
        String label,
        String[] args
    ) {
        if (!sender.hasPermission("cosmopro.admin")) {
            sender.sendMessage("Sem permissão!");
            return true;
        }

        if (args.length == 3 &&
            args[0].equalsIgnoreCase("dar")) {

            String gem = args[1].toLowerCase();
            Player target = Bukkit.getPlayerExact(args[2]);

            if (!names.containsKey(gem)) {
                sender.sendMessage("Joia desconhecida!");
                return true;
            }

            if (target == null) {
                sender.sendMessage("Jogador não encontrado!");
                return true;
            }

            if (owners.containsKey(gem)) {
                sender.sendMessage("Essa joia já possui um dono!");
                return true;
            }

            owners.put(gem, target.getUniqueId());
            giveGem(target, gem);
            saveOwners();

            sender.sendMessage("Joia entregue com sucesso!");

            target.sendMessage(
                ChatColor.GOLD + "Você recebeu " + names.get(gem) + "!"
            );

            return true;
        }

        sender.sendMessage(
            "/cosmo dar <forca|teleporte|vida|crescimento|fogo|resistencia> <jogador>"
        );

        return true;
    }
                }
