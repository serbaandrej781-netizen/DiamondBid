package ru.velvyntox.diamondbid;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/**
 * DiamondBid — основной класс плагина
 */
public class DiamondBidPlugin extends JavaPlugin implements Listener {

    public static Economy econ = null;
    public final List<AuctionItem> auctions = new ArrayList<>();
    private final Map<UUID, AuctionItem> pendingConfirmation = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // Регистрация команд и слушателей
        getCommand("ah").setExecutor(new CommandAH(this));
        getServer().getPluginManager().registerEvents(this, this);

        if (!setupEconomy()) {
            getLogger().severe("Vault или экономика не найдены. Отключаю плагин.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Обновлять scoreboard при заходе игрока
        Bukkit.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onJoin(PlayerJoinEvent e) {
                updateScoreboard(e.getPlayer());
            }
        }, this);

        getLogger().info("DiamondBid включён. Валюта: " + getConfig().getString("currencyName", "Ромбики"));
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return false;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    public void updateScoreboard(Player player) {
        double balance = econ.getBalance(player);
        String currency = getConfig().getString("currencyName", "Ромбики");
        org.bukkit.scoreboard.ScoreboardManager manager = Bukkit.getScoreboardManager();
        org.bukkit.scoreboard.Scoreboard board = manager.getNewScoreboard();
        org.bukkit.scoreboard.Objective obj = board.registerNewObjective("diamondbid_balance", "dummy", ChatColor.GREEN + "Баланс");
        obj.setDisplaySlot(org.bukkit.scoreboard.DisplaySlot.SIDEBAR);
        obj.getScore(ChatColor.YELLOW + currency + ": " + econ.format(balance)).setScore(1);
        player.setScoreboard(board);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        Inventory inv = e.getInventory();
        if (inv == null) return;
        String title = e.getView().getTitle();
        if (title.equals("Аукцион")) {
            e.setCancelled(true);
            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR) return;
            // найти лот по похожему предмету (по простоте — сравниваем isSimilar)
            for (AuctionItem a : new ArrayList<>(auctions)) {
                if (a.getItem().isSimilar(clicked)) {
                    openConfirmation((Player) e.getWhoClicked(), a);
                    break;
                }
            }
        } else if (title.equals("Подтвердить покупку")) {
            e.setCancelled(true);
            ItemStack clicked = e.getCurrentItem();
            if (clicked == null || clicked.getType() == Material.AIR) return;
            UUID uuid = e.getWhoClicked().getUniqueId();
            if (!pendingConfirmation.containsKey(uuid)) return;
            AuctionItem a = pendingConfirmation.get(uuid);

            if (clicked.getType() == Material.GREEN_WOOL) {
                Player buyer = (Player) e.getWhoClicked();
                double price = a.getPrice();
                if (econ.getBalance(buyer) >= price) {
                    EconomyResponse r1 = econ.withdrawPlayer(buyer, price);
                    EconomyResponse r2 = econ.depositPlayer(Bukkit.getOfflinePlayer(a.getSeller()), price);
                    if (r1.transactionSuccess() && r2.transactionSuccess()) {
                        buyer.getInventory().addItem(a.getItem());
                        buyer.sendMessage(ChatColor.GREEN + "Куплено за " + price + " " + getConfig().getString("currencyName", "Ромбики"));
                        if (Bukkit.getPlayer(a.getSeller()) != null) {
                            Player seller = Bukkit.getPlayer(a.getSeller());
                            seller.sendMessage(ChatColor.GREEN + "Твой предмет продан за " + price + " " + getConfig().getString("currencyName", "Ромбики"));
                            updateScoreboard(seller);
                        }
                        auctions.remove(a);
                        updateScoreboard(buyer);
                    } else {
                        buyer.sendMessage(ChatColor.RED + "Ошибка транзакции: " + r1.errorMessage);
                    }
                } else {
                    buyer.sendMessage(ChatColor.RED + "Недостаточно средств.");
                }
                pendingConfirmation.remove(uuid);
                buyer.closeInventory();
            } else if (clicked.getType() == Material.RED_WOOL) {
                Player p = (Player) e.getWhoClicked();
                pendingConfirmation.remove(uuid);
                p.closeInventory();
                p.sendMessage(ChatColor.YELLOW + "Покупка отменена.");
            }
        }
    }

    public void openAuctionGUI(Player player) {
        if (auctions.isEmpty()) {
            player.sendMessage(ChatColor.YELLOW + "Пока что лотов нет.");
            return;
        }
        int size = ((auctions.size() / 9) + 1) * 9;
        Inventory inv = Bukkit.createInventory(null, Math.max(9, size), "Аукцион");
        auctions.sort(Comparator.comparing(AuctionItem::getCreated));
        for (int i = 0; i < auctions.size(); i++) {
            AuctionItem a = auctions.get(i);
            ItemStack item = a.getItem();
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add(ChatColor.AQUA + "Цена: " + a.getPrice());
                lore.add(ChatColor.AQUA + "Продавец: " + Bukkit.getOfflinePlayer(a.getSeller()).getName());
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(i, item);
        }
        player.openInventory(inv);
    }

    public void openConfirmation(Player player, AuctionItem auctionItem) {
        Inventory inv = Bukkit.createInventory(null, 9, "Подтвердить покупку");
        ItemStack confirm = new ItemStack(Material.GREEN_WOOL);
        ItemMeta cm = confirm.getItemMeta();
        cm.setDisplayName(ChatColor.GREEN + "Купить");
        confirm.setItemMeta(cm);

        ItemStack cancel = new ItemStack(Material.RED_WOOL);
        ItemMeta xm = cancel.getItemMeta();
        xm.setDisplayName(ChatColor.RED + "Отмена");
        cancel.setItemMeta(xm);

        inv.setItem(3, confirm);
        inv.setItem(5, cancel);

        pendingConfirmation.put(player.getUniqueId(), auctionItem);
        player.openInventory(inv);
    }

    public void addAuction(ItemStack item, UUID seller, double price) {
        auctions.add(new AuctionItem(item, seller, price));
    }

    // Вспомогательный класс
    public static class AuctionItem {
        private final ItemStack item;
        private final UUID seller;
        private final double price;
        private final Date created;

        public AuctionItem(ItemStack item, UUID seller, double price) {
            this.item = item.clone();
            this.seller = seller;
            this.price = price;
            this.created = new Date();
        }

        public ItemStack getItem() { return item.clone(); }
        public UUID getSeller() { return seller; }
        public double getPrice() { return price; }
        public Date getCreated() { return created; }
    }
}
