package ru.velvyntox.diamondbid;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class CommandAH implements CommandExecutor {

    private final DiamondBidPlugin plugin;

    public CommandAH(DiamondBidPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Только игрок может использовать эту команду.");
            return true;
        }
        Player player = (Player) sender;

        if (args.length == 0) {
            plugin.openAuctionGUI(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("sell")) {
            if (args.length < 2) {
                player.sendMessage(ChatColor.RED + "Использование: /ah sell <цена>");
                return true;
            }
            try {
                double price = Double.parseDouble(args[1]);
                ItemStack item = player.getInventory().getItemInMainHand();
                if (item == null || item.getType().isAir()) {
                    player.sendMessage(ChatColor.RED + "В руке пусто.");
                    return true;
                }
                plugin.addAuction(item, player.getUniqueId(), price);
                player.getInventory().remove(item);
                player.sendMessage(ChatColor.GREEN + "Предмет выставлен на продажу за " + price + " " + plugin.getConfig().getString("currencyName", "Ромбики"));
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "Неверная цена.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("search")) {
            if (args.length < 2) {
                player.sendMessage(ChatColor.RED + "Использование: /ah search <название>");
                return true;
            }
            String q = args[1].toLowerCase();
            // Открыть GUI с результатами поиска
            // Для простоты — ищем по названию типа/displayname
            // Реализация: собрать временный список и открыть GUI (можно добавить метод в плагин)
            java.util.List<DiamondBidPlugin.AuctionItem> results = new java.util.ArrayList<>();
            for (DiamondBidPlugin.AuctionItem a : plugin.auctions) {
                String name = a.getItem().hasItemMeta() && a.getItem().getItemMeta().hasDisplayName()
                        ? a.getItem().getItemMeta().getDisplayName().toLowerCase()
                        : a.getItem().getType().name().toLowerCase();
                if (name.contains(q)) results.add(a);
            }
            if (results.isEmpty()) {
                player.sendMessage(ChatColor.YELLOW + "Ничего не найдено по запросу: " + q);
                return true;
            }
            // Открыть временный GUI с результатами
            int size = ((results.size() / 9) + 1) * 9;
            org.bukkit.inventory.Inventory inv = Bukkit.createInventory(null, Math.max(9, size), "Аукцион - Результаты");
            for (int i = 0; i < results.size(); i++) {
                org.bukkit.inventory.ItemStack item = results.get(i).getItem();
                org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    java.util.List<String> lore = new java.util.ArrayList<>();
                    lore.add(ChatColor.AQUA + "Цена: " + results.get(i).getPrice());
                    lore.add(ChatColor.AQUA + "Продавец: " + Bukkit.getOfflinePlayer(results.get(i).getSeller()).getName());
                    meta.setLore(lore);
                    item.setItemMeta(meta);
                }
                inv.setItem(i, item);
            }
            player.openInventory(inv);
            return true;
        }

        return true;
    }
}
